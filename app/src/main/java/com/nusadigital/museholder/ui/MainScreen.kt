package com.nusadigital.museholder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nusadigital.museholder.data.Account
import com.nusadigital.museholder.ui.theme.ActiveGreen
import com.nusadigital.museholder.ui.theme.DangerBg
import com.nusadigital.museholder.ui.theme.DangerRed
import com.nusadigital.museholder.ui.theme.GradientEnd
import com.nusadigital.museholder.ui.theme.GradientStart
import com.nusadigital.museholder.ui.theme.OnSurfaceMuted
import com.nusadigital.museholder.ui.theme.SurfaceDark
import com.nusadigital.museholder.ui.theme.SurfaceDark2
import com.nusadigital.museholder.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatLastActive(millis: Long): String {
    return SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(millis))
}

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onAddAccount: () -> Unit,
    onOpenAccount: (Long) -> Unit,
    onOpenWorkspace: () -> Unit
) {
    val accounts by viewModel.accounts.collectAsState()
    val refreshing by viewModel.refreshing.collectAsState()
    val message by viewModel.message.collectAsState()

    var editTarget by remember { mutableStateOf<Account?>(null) }
    var deleteTarget by remember { mutableStateOf<Account?>(null) }
    var signOutTarget by remember { mutableStateOf<Account?>(null) }
    var showAbout by remember { mutableStateOf(false) }

    val signedInCount = accounts.count { it.signedIn }
    val primaryEmail = viewModel.primaryEmail(accounts)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F14))
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(12.dp)) }

        // Header gradient card.
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(GradientStart, GradientEnd)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "M",
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Text(
                        text = "Muse Multi Agent",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Masuk sebagai + help.
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = primaryEmail?.let { "Masuk sebagai: $it" }
                        ?: "Belum ada akun — tambah akun dulu",
                    fontSize = 14.sp,
                    color = OnSurfaceMuted,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(SurfaceDark2)
                        .clickable { showAbout = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "?", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        // Tambah Akun + Refresh.
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onAddAccount,
                    enabled = accounts.size < 10,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GradientStart,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "+ Tambah Akun", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { viewModel.refreshAll() },
                    enabled = !refreshing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceDark2,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(text = "Refresh", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Counter.
        item {
            Text(
                text = "${accounts.size}/10 akun",
                fontSize = 14.sp,
                color = OnSurfaceMuted
            )
        }

        // Banner ruang kerja.
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .clickable { onOpenWorkspace() }
                    .padding(vertical = 18.dp, horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Buka ruang kerja",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (signedInCount > 0) {
                        Text(
                            text = "$signedInCount akun aktif siap mengobrol",
                            fontSize = 13.sp,
                            color = OnSurfaceMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Pesan status (mis. hasil refresh).
        if (message != null) {
            item {
                Text(
                    text = message ?: "",
                    fontSize = 13.sp,
                    color = OnSurfaceMuted
                )
            }
        }

        // Daftar akun.
        if (accounts.isEmpty()) {
            item {
                Text(
                    text = "Belum ada akun. Ketuk \"+ Tambah Akun\" lalu masuk dengan Google ke Muse.",
                    fontSize = 14.sp,
                    color = OnSurfaceMuted,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(accounts, key = { it.id }) { account ->
                AccountCard(
                    account = account,
                    onOpen = { onOpenAccount(account.id) },
                    onEdit = { editTarget = account },
                    onDelete = { deleteTarget = account },
                    onSignOut = { signOutTarget = account }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    // Dialog edit nama.
    editTarget?.let { acc ->
        var newLabel by remember(acc.id) { mutableStateOf(acc.label) }
        AlertDialog(
            onDismissRequest = { editTarget = null },
            title = { Text("Ubah nama akun") },
            text = {
                OutlinedTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it },
                    label = { Text("Nama tampilan (mis. Sofia, Jarvis)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newLabel.isNotBlank()) {
                        viewModel.renameAccount(acc, newLabel)
                    }
                    editTarget = null
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) { Text("Batal") }
            }
        )
    }

    // Dialog hapus.
    deleteTarget?.let { acc ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus akun ini?") },
            text = { Text("Akun ${acc.label} (${acc.email}) akan dihapus dari aplikasi.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAccount(acc)
                    deleteTarget = null
                }) { Text("Ya", color = DangerRed) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Tidak") }
            }
        )
    }

    // Dialog keluar sesi.
    signOutTarget?.let { acc ->
        AlertDialog(
            onDismissRequest = { signOutTarget = null },
            title = { Text("Keluar sesi?") },
            text = { Text("Sesi Muse ${acc.label} akan dihapus dari perangkat ini.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.signOutAccount(acc)
                    signOutTarget = null
                }) { Text("Ya", color = DangerRed) }
            },
            dismissButton = {
                TextButton(onClick = { signOutTarget = null }) { Text("Tidak") }
            }
        )
    }

    // Dialog tentang.
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("Tentang") },
            text = {
                Text(
                    "Muse Multi Agent menyimpan beberapa sesi Muse (muse.ai) di satu aplikasi. " +
                        "Setiap akun masuk lewat WebView dengan akun Google-nya sendiri, dan " +
                        "sesinya disimpan terpisah per akun di perangkat ini. Aplikasi ini " +
                        "bukan produk resmi Muse dan tidak memakai API login publik (tidak ada). " +
                        "Kredensial, token, dan cookie tidak pernah dikirim ke mana pun."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun AccountCard(
    account: Account,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSignOut: () -> Unit
) {
    val initial = account.label.firstOrNull()?.uppercase() ?: "?"
    val avatarColor = Color(account.color)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceDark)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(avatarColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = account.label,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = account.email,
                    fontSize = 14.sp,
                    color = OnSurfaceMuted
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(if (account.signedIn) ActiveGreen else Color.Gray)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (account.signedIn) {
                    "Aktif — terakhir ${formatLastActive(account.lastActiveAt)}"
                } else {
                    "Keluar — perlu masuk lagi"
                },
                fontSize = 14.sp,
                color = if (account.signedIn) ActiveGreen else OnSurfaceMuted
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onOpen,
                enabled = account.signedIn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GradientStart,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Buka", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onEdit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceDark2,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Edit")
            }
            Button(
                onClick = onDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DangerBg,
                    contentColor = DangerRed
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Hapus")
            }
        }

        Button(
            onClick = onSignOut,
            enabled = account.signedIn,
            colors = ButtonDefaults.buttonColors(
                containerColor = SurfaceDark2,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Keluar sesi")
        }
    }
}
