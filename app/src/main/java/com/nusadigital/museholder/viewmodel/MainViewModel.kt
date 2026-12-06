package com.nusadigital.museholder.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nusadigital.museholder.data.Account
import com.nusadigital.museholder.data.AppDatabase
import com.nusadigital.museholder.data.CookieHelper
import com.nusadigital.museholder.data.SessionChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).accountDao()

    val accounts: StateFlow<List<Account>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() { _message.value = null }

    fun renameAccount(account: Account, newLabel: String) {
        viewModelScope.launch {
            dao.update(account.copy(label = newLabel.trim()))
        }
    }

    fun deleteAccount(account: Account) {
        viewModelScope.launch {
            dao.delete(account)
        }
    }

    /** Keluar sesi: hapus cookie tersimpan akun ini dan tandai keluar. */
    fun signOutAccount(account: Account) {
        viewModelScope.launch {
            dao.update(account.copy(signedIn = false, cookiesJson = ""))
            // Kalau sesi yang sedang aktif di WebView adalah akun ini,
            // cookie global juga dibersihkan saat berikutnya membuka akun.
            _message.value = "Sesi ${account.label} sudah dikeluarkan."
        }
    }

    /** Refresh: periksa ulang status sesi tiap akun yang masih masuk. */
    fun refreshAll() {
        viewModelScope.launch {
            _refreshing.value = true
            try {
                val list = dao.getAll()
                var active = 0
                for (acc in list) {
                    if (!acc.signedIn) continue
                    val alive = SessionChecker.isSessionAlive(acc.cookiesJson)
                    if (alive) {
                        active++
                        dao.update(acc.copy(lastActiveAt = System.currentTimeMillis()))
                    } else {
                        dao.update(acc.copy(signedIn = false))
                    }
                }
                _message.value = "Refresh selesai: $active akun aktif."
            } catch (e: Exception) {
                _message.value = "Refresh gagal: ${e.message}"
            } finally {
                _refreshing.value = false
            }
        }
    }

    /** Akun utama = akun pertama yang masih masuk (untuk "Masuk sebagai"). */
    fun primaryEmail(accounts: List<Account>): String? {
        return accounts.firstOrNull { it.signedIn }?.email
    }
}
