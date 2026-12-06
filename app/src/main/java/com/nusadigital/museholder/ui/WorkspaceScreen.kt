package com.nusadigital.museholder.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nusadigital.museholder.data.Account
import com.nusadigital.museholder.data.CookieHelper
import com.nusadigital.museholder.data.MuseDom
import com.nusadigital.museholder.data.RelayMessage
import com.nusadigital.museholder.ui.theme.ActiveGreen
import com.nusadigital.museholder.ui.theme.DangerBg
import com.nusadigital.museholder.ui.theme.DangerRed
import com.nusadigital.museholder.ui.theme.GradientStart
import com.nusadigital.museholder.ui.theme.OnSurfaceMuted
import com.nusadigital.museholder.ui.theme.SurfaceDark
import com.nusadigital.museholder.ui.theme.SurfaceDark2
import com.nusadigital.museholder.viewmodel.ChatMode
import com.nusadigital.museholder.viewmodel.RelayWebOps
import com.nusadigital.museholder.viewmodel.WorkspaceViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

private fun formatTime(millis: Long): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}

/**
 * Controller WebView untuk chat/relay: membungkus WebView asli dan menyediakan
 * operasi suspend (load, eval JS, ganti cookie) yang dipakai ViewModel.
 */
private class RelayWebController(val webView: WebView) : RelayWebOps {
    @Volatile
    private var pageFinished: (() -> Unit)? = null

    init {
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                pageFinished?.invoke()
                pageFinished = null
            }
        }
    }

    override suspend fun load(url: String) {
        // onPageFinished bisa tidak kunjung menyala (mis. redirect SPA);
        // batasi 30 detik lalu lanjut — pemanggil mem-poll DOM sendiri.
        withTimeoutOrNull(30_000) {
            suspendCancellableCoroutine<Unit> { cont ->
                pageFinished = {
                    if (cont.isActive) cont.resume(Unit)
                }
                webView.post { webView.loadUrl(url) }
            }
        }
    }

    override suspend fun eval(js: String): String? {
        return suspendCancellableCoroutine { cont ->
            webView.post {
                try {
                    webView.evaluateJavascript(js) { result ->
                        if (cont.isActive) {
                            cont.resume(MuseDom.decodeJsResult(result))
                        }
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    override suspend fun restoreCookies(snapshotJson: String): Boolean {
        suspendCancellableCoroutine<Unit> { cont ->
            CookieHelper.restore(snapshotJson) {
                if (cont.isActive) cont.resume(Unit)
            }
        }
        // Beri waktu cookie terpasang di WebView, lalu verifikasi bahwa
        // cookie muse.ai benar-benar ada sebelum halaman dimuat.
        delay(500)
        return CookieHelper.hasMuseCookieNow()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WorkspaceScreen(
    viewModel: WorkspaceViewModel,
    onBack: () -> Unit
) {
    val accounts by viewModel.accounts.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val running by viewModel.running.collectAsState()
    val status by viewModel.status.collectAsState()
    val messages by viewModel.sessionMessages().collectAsState()
    val selectedDirectId by viewModel.selectedDirectAccountId.collectAsState()
    val directBusy by viewModel.directBusy.collectAsState()

    val signedIn = accounts.filter { it.signedIn }
    var pickedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var topic by remember { mutableStateOf("") }
    var directText by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val listState = rememberLazyListState()

    val selectedDirect = signedIn.firstOrNull { it.id == selectedDirectId }

    // Pasang WebView ops ke ViewModel begitu WebView siap.
    LaunchedEffect(webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        viewModel.webOps = RelayWebController(wv)
    }

    // Berhenti relay saat keluar layar.
    DisposableEffect(Unit) {
        onDispose { viewModel.stopRelay() }
    }

    // Auto-scroll ke pesan terbaru.
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F14))
    ) {
        // Bar atas.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Text(text = "‹", fontSize = 30.sp, color = Color.White)
            }
            Text(
                text = "Ruang Kerja",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        // WebView pratinjau (sesi Muse yang sedang dipakai).
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.setSupportMultipleWindows(false)
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
                            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = WebChromeClient()
                    webViewRef = this
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
        )

        // Pilihan mode: chat langsung / obrolan otomatis.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = mode == ChatMode.DIRECT,
                onClick = { viewModel.setMode(ChatMode.DIRECT) },
                label = { Text("Chat Langsung") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = GradientStart,
                    selectedLabelColor = Color.White,
                    containerColor = SurfaceDark2,
                    labelColor = Color.White
                )
            )
            FilterChip(
                selected = mode == ChatMode.RELAY,
                onClick = { viewModel.setMode(ChatMode.RELAY) },
                label = { Text("Obrolan Otomatis") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = GradientStart,
                    selectedLabelColor = Color.White,
                    containerColor = SurfaceDark2,
                    labelColor = Color.White
                )
            )
        }

        // Pemilih akun.
        Text(
            text = if (mode == ChatMode.DIRECT) "Pilih Muse yang mau diberi tugas"
            else "Pilih akun (minimal 2)",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (signedIn.isEmpty()) {
                Text(
                    text = "Belum ada akun yang masuk. Tambah akun dulu di halaman utama.",
                    fontSize = 13.sp,
                    color = OnSurfaceMuted
                )
            } else {
                signedIn.forEach { acc ->
                    val selected = if (mode == ChatMode.DIRECT) {
                        selectedDirectId == acc.id
                    } else {
                        pickedIds.contains(acc.id)
                    }
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (mode == ChatMode.DIRECT) {
                                viewModel.openDirectChat(acc)
                            } else {
                                pickedIds = if (selected) pickedIds - acc.id
                                else pickedIds + acc.id
                            }
                        },
                        label = { Text(acc.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GradientStart,
                            selectedLabelColor = Color.White,
                            containerColor = SurfaceDark2,
                            labelColor = Color.White
                        )
                    )
                }
            }
        }

        // Header chat ala WA: nama + avatar Muse yang sedang diajak bicara.
        if (mode == ChatMode.DIRECT && selectedDirect != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(selectedDirect.color)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectedDirect.label.firstOrNull()?.uppercase() ?: "?",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = selectedDirect.label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = selectedDirect.email,
                        fontSize = 12.sp,
                        color = OnSurfaceMuted
                    )
                }
            }
        }

        if (status.isNotBlank()) {
            Text(
                text = status,
                fontSize = 13.sp,
                color = if (status.startsWith("Relay berhenti") ||
                    status.contains("tidak bisa") ||
                    status.contains("Tidak menemukan") ||
                    status.contains("Tidak ada balasan") ||
                    status.contains("sudah keluar")
                ) DangerRed else ActiveGreen,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Log percakapan ala WhatsApp.
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Text(
                        text = if (mode == ChatMode.DIRECT) {
                            "Pilih Muse di atas, lalu tulis tugas di bawah dan kirim."
                        } else {
                            "Pilih minimal 2 akun, tulis topik, lalu ketuk \"Mulai Obrolan\"."
                        },
                        fontSize = 13.sp,
                        color = OnSurfaceMuted,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    RelayMessageRow(msg, accounts)
                }
            }
        }

        // Bar bawah: input chat langsung (ala WA) atau kontrol relay.
        if (mode == ChatMode.DIRECT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = directText,
                    onValueChange = { directText = it },
                    placeholder = { Text("Tulis tugas untuk Muse…") },
                    modifier = Modifier.weight(1f),
                    singleLine = false,
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp)
                )
                Button(
                    onClick = {
                        val text = directText
                        directText = ""
                        viewModel.sendDirectMessage(text)
                    },
                    enabled = selectedDirect != null && !directBusy && directText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GradientStart,
                        contentColor = Color.White,
                        disabledContainerColor = SurfaceDark2,
                        disabledContentColor = OnSurfaceMuted
                    ),
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    Text(text = "➤", fontSize = 20.sp)
                }
            }
        } else {
            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                label = { Text("Topik / pesan pertama") },
                placeholder = { Text("Contoh: Diskusikan ide konten untuk channel YouTube…") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                singleLine = false,
                maxLines = 3
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val picked = signedIn.filter { pickedIds.contains(it.id) }
                        viewModel.startRelay(topic, picked)
                    },
                    enabled = !running,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GradientStart,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Mulai Obrolan", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { viewModel.stopRelay() },
                    enabled = running,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DangerBg,
                        contentColor = DangerRed
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Berhenti")
                }
            }
        }

        Text(
            text = "Pesan dikirim lewat WebView sesi Muse akun itu. Kalau tampilan " +
                "web Muse berubah, pengiriman bisa gagal — aplikasi akan memberi " +
                "tahu akun mana yang gagal dan kenapa.",
            fontSize = 11.sp,
            color = OnSurfaceMuted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
    }
}

/** Satu gelembung pesan ala WhatsApp. */
@Composable
private fun RelayMessageRow(msg: RelayMessage, accounts: List<Account>) {
    val isUser = msg.kind == "USER"
    val isSystem = msg.kind == "SYSTEM"
    if (isSystem) {
        // Pesan sistem: kecil, di tengah.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = msg.content,
                fontSize = 12.sp,
                color = DangerRed,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(DangerBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        return
    }
    val account = accounts.firstOrNull { it.id == msg.accountId }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (account != null) Color(account.color) else GradientStart
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = msg.senderLabel.firstOrNull()?.uppercase() ?: "?",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .background(if (isUser) GradientStart else SurfaceDark)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (!isUser) {
                Text(
                    text = msg.senderLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = GradientStart
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = msg.content,
                fontSize = 14.sp,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatTime(msg.timestamp),
                fontSize = 10.sp,
                color = if (isUser) Color(0xFFE0D4FF) else OnSurfaceMuted,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}
