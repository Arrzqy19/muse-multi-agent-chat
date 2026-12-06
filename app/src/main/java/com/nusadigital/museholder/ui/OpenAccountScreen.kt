package com.nusadigital.museholder.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nusadigital.museholder.data.AppDatabase
import com.nusadigital.museholder.data.CookieHelper
import com.nusadigital.museholder.data.MuseDom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Buka workspace Muse satu akun (layar penuh). Sebelum WebView dimuat,
 * cookie diganti ke sesi akun ini saja supaya akun yang benar tetap masuk.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OpenAccountScreen(
    accountId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var label by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(accountId) {
        val account = withContext(Dispatchers.IO) {
            AppDatabase.get(context).accountDao().getById(accountId)
        }
        if (account == null) {
            onBack()
            return@LaunchedEffect
        }
        label = account.label
        // Ganti sesi WebView ke akun ini, lalu tandai siap dimuat.
        CookieHelper.restore(account.cookiesJson) {
            ready = true
        }
        // Perbarui "terakhir aktif".
        withContext(Dispatchers.IO) {
            AppDatabase.get(context).accountDao().update(
                account.copy(lastActiveAt = System.currentTimeMillis())
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F14))
    ) {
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
                text = label,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        if (ready) {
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
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        loadUrl(MuseDom.MUSE_HOME_URL)
                        webViewRef = this
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            Text(
                text = "Memuat sesi ${label.ifBlank { "akun" }}…",
                color = Color.White,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
