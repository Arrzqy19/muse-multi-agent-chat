package com.nusadigital.museholder.viewmodel

import android.app.Application
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nusadigital.museholder.data.Account
import com.nusadigital.museholder.data.AppDatabase
import com.nusadigital.museholder.ui.theme.AvatarColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LoginViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).accountDao()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    fun clearError() { _error.value = null }

    /**
     * Simpan akun dari cookie yang sudah diambil WebView.
     * [email] dan [label] diisi dari hasil baca halaman, atau dari input pengguna.
     */
    fun saveAccount(email: String, label: String, cookiesJson: String) {
        if (email.isBlank() || cookiesJson.isBlank()) {
            _error.value = "Belum terdeteksi sesi Muse. Pastikan kamu sudah masuk ke Muse di halaman ini, lalu coba lagi."
            return
        }
        viewModelScope.launch {
            _saving.value = true
            try {
                val count = dao.count()
                if (count >= 10) {
                    _error.value = "Maksimal 10 akun."
                    _saving.value = false
                    return@launch
                }
                val displayLabel = label.ifBlank { email.substringBefore("@") }
                val color = AvatarColors[(count % AvatarColors.size).toInt()]
                val account = Account(
                    label = displayLabel,
                    email = email.trim(),
                    cookiesJson = cookiesJson,
                    signedIn = true,
                    lastActiveAt = System.currentTimeMillis(),
                    color = color.toArgb()
                )
                dao.insert(account)
                _saved.value = true
            } catch (e: Exception) {
                _error.value = "Gagal menyimpan akun: ${e.message}"
            } finally {
                _saving.value = false
            }
        }
    }
}
