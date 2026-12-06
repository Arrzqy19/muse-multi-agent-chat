package com.nusadigital.museholder.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nusadigital.museholder.data.CookieHelper
import com.nusadigital.museholder.data.MuseDom
import com.nusadigital.museholder.ui.theme.GradientStart
import com.nusadigital.museholder.ui.theme.OnSurfaceMuted
import com.nusadigital.museholder.viewmodel.LoginViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Layar tambah akun: WebView ke muse.ai. Pengguna masuk dengan Google,
 * lalu ketuk "Simpan Akun Ini". Cookie sesi disimpan per akun (lokal saja).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: LoginViewModel = viewModel()
) {
    val saving by viewModel.saving.collectAsState()
    val error by viewModel.error.collectAsState()
    val saved by viewModel.saved.collectAsState()
    val scope = rememberCoroutineScope()

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showEmailDialog by remember { mutableStateOf(false) }
    var pendingCookies by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var labelInput by remember { mutableStateOf("") }

    if (saved) {
        onSaved()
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
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Text(text = "‹", fontSize = 30.sp, color = Color.White)
            }
            Text(
                text = "Tambah Akun Muse",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Text(
            text = "Masuk dengan akun Google yang berbeda — halaman login dimulai " +
                "dari awal. Setelah berhasil masuk ke Muse (muse.ai), ketuk " +
                "\"Simpan Akun Ini\" di bawah. Sesi hanya disimpan di perangkat " +
                "ini, tidak dikirim ke mana pun.",
            fontSize = 13.sp,
            color = OnSurfaceMuted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        // WebView.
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
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(false)
                    // User agent Chrome agar Google tidak menolak login di WebView.
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
                            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            url: String?
                        ): Boolean {
                            return false
                        }
                    }
                    webChromeClient = WebChromeClient()
                    // Mulai dari halaman login yang bersih: hapus dulu semua
                    // cookie WebView supaya tidak langsung masuk sebagai akun
                    // yang sudah tersimpan, lalu baru muat Muse. Akun yang
                    // sudah tersimpan aman (cookie-nya ada di Room, baru
                    // diambil saat tombol "Simpan Akun Ini" ditekan).
                    CookieHelper.clearAll { loadUrl(MuseDom.MUSE_HOME_URL) }
                    webViewRef = this
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )

        if (error != null) {
            Text(
                text = error ?: "",
                fontSize = 13.sp,
                color = Color(0xFFEF4444),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        Button(
            onClick = {
                val wv = webViewRef ?: return@Button
                scope.launch {
                    viewModel.clearError()
                    val snapshot = CookieHelper.snapshot()
                    if (!CookieHelper.looksLikeMuseSession(snapshot)) {
                        viewModel.clearError()
                        // Beri tahu lewat error state dengan memanggil save yang
                        // akan menampilkan pesan (atau tampilkan langsung).
                        // Di sini tampilkan pesan lewat ViewModel:
                        // (menggunakan saveAccount agar pesan konsisten)
                        viewModel.saveAccount("", "", "")
                        return@launch
                    }
                    pendingCookies = snapshot
                    // Coba baca email dari halaman.
                    val email = readEmailFromWebView(wv)
                    if (email.isNullOrBlank()) {
                        emailInput = ""
                        labelInput = ""
                        showEmailDialog = true
                    } else {
                        viewModel.saveAccount(
                            email = email,
                            label = email.substringBefore("@"),
                            cookiesJson = snapshot
                        )
                    }
                }
            },
            enabled = !saving,
            colors = ButtonDefaults.buttonColors(
                containerColor = GradientStart,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(52.dp)
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Text("Simpan Akun Ini", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // Dialog isi email manual (kalau email tidak terbaca dari halaman).
    if (showEmailDialog) {
        AlertDialog(
            onDismissRequest = { showEmailDialog = false },
            title = { Text("Email akun ini") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Email akun ini tidak terbaca otomatis. Ketik email Google-nya:")
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("Email Google") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("Nama tampilan (opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (emailInput.isNotBlank()) {
                        viewModel.saveAccount(
                            email = emailInput.trim(),
                            label = labelInput.trim().ifBlank { emailInput.substringBefore("@") },
                            cookiesJson = pendingCookies
                        )
                        showEmailDialog = false
                    }
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showEmailDialog = false }) { Text("Batal") }
            }
        )
    }
}

/** Baca email akun dari halaman WebView (best-effort). */
private suspend fun readEmailFromWebView(webView: WebView): String? {
    return suspendCancellableCoroutine { cont ->
        try {
            webView.evaluateJavascript(MuseDom.readAccountEmailJs()) { result ->
                if (!cont.isActive) return@evaluateJavascript
                try {
                    val decoded = MuseDom.decodeJsResult(result)
                    val obj = JSONObject(decoded ?: "{}")
                    val email = obj.optString("email", "")
                    cont.resume(if (email.isBlank()) null else email)
                } catch (_: Exception) {
                    cont.resume(null)
                }
            }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }
}
