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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.nusadigital.museholder.viewmodel.RelayWebOps
import com.nusadigital.museholder.viewmodel.WorkspaceViewModel
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

private fun formatTime(millis: Long): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}

/**
 * Controller WebView untuk relay: membungkus WebView asli dan menyediakan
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
        suspendCancellableCoroutine<Unit> { cont ->
            pageFinished = {
                if (cont.isActive) cont.resume(Unit)
            }
            webView.post { webView.loadUrl(url) }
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

    override suspend fun restoreCookies(snapshotJson: String) {
        suspendCancellableCoroutine<Unit> { cont ->
            CookieHelper.restore(snapshotJson) {
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WorkspaceScreen(
    viewModel: WorkspaceViewModel,
    onBack: () -> Unit
) {
    val accounts by viewModel.accounts.collectAsState()
    val running by viewModel.running.collectAsState()
    val status by viewModel.status.collectAsState()
    val messages by viewModel.sessionMessages().collectAsState()

    val signedIn = accounts.filter { it.signedIn }
    var pickedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var topic by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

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

        // WebView pratinjau (sesi Muse yang sedang dipakai relay).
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
                .height(220.dp)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
        )

        // Pemilih akun.
        Text(
            text = "Pilih akun (minimal 2)",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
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
                    val selected = pickedIds.contains(acc.id)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            pickedIds = if (selected) pickedIds - acc.id else pickedIds + acc.id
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

        // Topik + tombol mulai/berhenti.
        OutlinedTextField(
            value = topic,
            onValueChange = { topic = it },
            label = { Text("Topik / pesan pertama") },
            placeholder = { Text("Contoh: Diskusikan ide konten untuk channel YouTube…") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = false,
            maxLines = 3
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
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

        if (status.isNotBlank()) {
            Text(
                text = status,
                fontSize = 13.sp,
                color = if (status.startsWith("Relay berhenti")) DangerRed else ActiveGreen,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        // Log percakapan.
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
                        text = "Belum ada percakapan. Pilih akun, tulis topik, lalu ketuk \"Mulai Obrolan\".",
                        fontSize = 13.sp,
                        color = OnSurfaceMuted,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    RelayMessageRow(msg)
                }
            }
        }

        Text(
            text = "Relay bekerja lewat WebView tiap akun Muse. Kalau tampilan web Muse " +
                "berubah, relay bisa gagal — aplikasi akan memberi tahu akun mana yang " +
                "gagal dan kenapa.",
            fontSize = 11.sp,
            color = OnSurfaceMuted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun RelayMessageRow(msg: RelayMessage) {
    val isUser = msg.kind == "USER"
    val isSystem = msg.kind == "SYSTEM"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isSystem) Color.Gray else GradientStart),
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
                .clip(RoundedCornerShape(14.dp))
                .background(
                    when {
                        isUser -> GradientStart
                        isSystem -> DangerBg
                        else -> SurfaceDark
                    }
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = "${msg.senderLabel} • ${formatTime(msg.timestamp)}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isUser) Color(0xFFE0D4FF) else OnSurfaceMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = msg.content,
                fontSize = 14.sp,
                color = Color.White
            )
        }
    }
}
