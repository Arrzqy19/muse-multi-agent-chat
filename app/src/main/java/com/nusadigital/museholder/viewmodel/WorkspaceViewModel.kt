package com.nusadigital.museholder.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nusadigital.museholder.data.Account
import com.nusadigital.museholder.data.AppDatabase
import com.nusadigital.museholder.data.MuseDom
import com.nusadigital.museholder.data.RelayMessage
import com.nusadigital.museholder.data.RelaySession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Operasi WebView yang dibutuhkan relay. Diimplementasikan oleh layar
 * (WorkspaceScreen) dengan WebView sungguhan; ViewModel hanya memakai
 * interface ini supaya logika relay terpisah dari Android WebView.
 */
interface RelayWebOps {
    /** Muat URL dan tunggu sampai halaman selesai dimuat. */
    suspend fun load(url: String)

    /** Jalankan JS dan kembalikan hasil evaluateJavascript (string JSON). */
    suspend fun eval(js: String): String?

    /** Pulihkan cookie akun (ganti sesi WebView ke akun itu). */
    suspend fun restoreCookies(snapshotJson: String)
}

class WorkspaceViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val accountDao = db.accountDao()
    private val relayDao = db.relayDao()

    val accounts: StateFlow<List<Account>> =
        accountDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** WebView ops, dipasang oleh WorkspaceScreen saat WebView siap. */
    var webOps: RelayWebOps? = null

    private val _sessionId = MutableStateFlow<Long?>(null)
    val sessionId: StateFlow<Long?> = _sessionId.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    private var relayJob: Job? = null
    private var currentSessionMessages: MutableStateFlow<List<RelayMessage>> =
        MutableStateFlow(emptyList())

    fun observeSessionMessages(sessionId: Long) {
        viewModelScope.launch {
            relayDao.observeMessages(sessionId).collect {
                currentSessionMessages.value = it
            }
        }
    }

    fun sessionMessages(): StateFlow<List<RelayMessage>> = currentSessionMessages

    /** Mulai relay: buat sesi baru, simpan topik sebagai pesan pengguna, lalu jalan. */
    fun startRelay(topic: String, picked: List<Account>) {
        val ops = webOps
        if (ops == null) {
            _status.value = "WebView belum siap. Coba lagi sebentar lagi."
            return
        }
        if (picked.size < 2) {
            _status.value = "Pilih minimal 2 akun yang masih masuk."
            return
        }
        if (topic.isBlank()) {
            _status.value = "Tulis topik / pesan pertama dulu."
            return
        }
        relayJob?.cancel()
        _running.value = true
        _status.value = "Memulai…"
        relayJob = viewModelScope.launch {
            val sessionId = relayDao.insertSession(
                RelaySession(
                    topic = topic.trim(),
                    accountIdsCsv = picked.joinToString(",") { it.id.toString() }
                )
            )
            _sessionId.value = sessionId
            observeSessionMessages(sessionId)
            relayDao.insertMessage(
                RelayMessage(
                    sessionId = sessionId,
                    accountId = null,
                    senderLabel = "Anda",
                    content = topic.trim(),
                    kind = "USER"
                )
            )
            try {
                runRelay(sessionId, topic.trim(), picked, ops)
            } catch (e: Exception) {
                if (isActive) {
                    _status.value = "Relay berhenti: ${e.message}"
                }
            } finally {
                _running.value = false
            }
        }
    }

    fun stopRelay() {
        relayJob?.cancel()
        relayJob = null
        _running.value = false
        _status.value = "Relay dihentikan."
    }

    private suspend fun runRelay(
        sessionId: Long,
        firstMessage: String,
        picked: List<Account>,
        ops: RelayWebOps
    ) {
        var currentText = firstMessage
        var previousReply = ""
        var turn = 0
        while (true) {
            val account = picked[turn % picked.size]
            _status.value = "Giliran: ${account.label}"
            // 1) Ganti sesi WebView ke akun ini.
            ops.restoreCookies(account.cookiesJson)
            // 2) Muat Muse.
            ops.load(MuseDom.MUSE_HOME_URL)
            // 3) Kirim pesan (balasan sebelumnya / topik).
            val sendJson = ops.eval(MuseDom.sendMessageJs(currentText))
            val sendOk = sendJson?.let { parseOk(it) } ?: false
            if (!sendOk) {
                val reason = sendJson?.let { parseError(it) }
                    ?: "tidak bisa menemukan kolom chat"
                failRelay(
                    sessionId, account,
                    "tidak bisa mengirim pesan ke Muse ($reason). " +
                        "Tampilan web Muse mungkin berubah."
                )
                return
            }
            // 4) Tunggu balasan.
            _status.value = "Menunggu balasan ${account.label}…"
            val reply = waitForReply(ops, previousReply)
            if (reply == null) {
                failRelay(
                    sessionId, account,
                    "tidak ada balasan dari Muse dalam batas waktu. " +
                        "Mungkin sesi akun ini sudah keluar atau tampilan web Muse berubah."
                )
                return
            }
            // 5) Simpan balasan sebagai pesan akun ini.
            relayDao.insertMessage(
                RelayMessage(
                    sessionId = sessionId,
                    accountId = account.id,
                    senderLabel = account.label,
                    content = reply,
                    kind = "AGENT"
                )
            )
            previousReply = reply
            currentText = reply
            turn++
            delay(2000)
        }
    }

    /** Poll DOM sampai ada balasan baru (maks ~120 detik). */
    private suspend fun waitForReply(ops: RelayWebOps, previousReply: String): String? {
        val deadline = System.currentTimeMillis() + 120_000L
        while (System.currentTimeMillis() < deadline) {
            val json = ops.eval(MuseDom.readLastReplyJs(previousReply))
            if (json != null) {
                try {
                    val obj = JSONObject(json)
                    if (obj.optBoolean("ok", false) &&
                        obj.optBoolean("isNew", false)
                    ) {
                        val text = obj.optString("text", "").trim()
                        if (text.isNotEmpty()) return text
                    }
                } catch (_: Exception) {
                }
            }
            delay(3000)
        }
        return null
    }

    private suspend fun failRelay(sessionId: Long, account: Account, reason: String) {
        relayDao.insertMessage(
            RelayMessage(
                sessionId = sessionId,
                accountId = null,
                senderLabel = "Sistem",
                content = "Relay berhenti: ${account.label} $reason",
                kind = "SYSTEM"
            )
        )
        _status.value = "Relay berhenti: ${account.label} $reason"
        _running.value = false
    }

    private fun parseOk(json: String): Boolean {
        return try {
            JSONObject(json).optBoolean("ok", false)
        } catch (_: Exception) {
            false
        }
    }

    private fun parseError(json: String): String {
        return try {
            JSONObject(json).optString("error", "unknown")
        } catch (_: Exception) {
            "unknown"
        }
    }
}
