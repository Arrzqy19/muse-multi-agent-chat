package com.nusadigital.museholder.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Satu akun Muse. Sesi (cookie WebView) disimpan sebagai JSON di [cookiesJson]
 * dan TIDAK PERNAH dikirim ke mana pun — hanya dipakai lokal untuk membuka
 * sesi akun ini lagi.
 */
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Nama tampilan, bisa diubah pengguna (mis. Sofia, Jarvis). */
    val label: String,
    /** Email Google akun ini. */
    val email: String,
    /** Cookie sesi Muse/Google hasil login, format JSON (lihat CookieHelper). */
    val cookiesJson: String = "",
    /** Apakah akun ini masih masuk (punya sesi tersimpan). */
    val signedIn: Boolean = true,
    /** Terakhir kali sesi akun ini terverifikasi aktif (epoch millis). */
    val lastActiveAt: Long = System.currentTimeMillis(),
    /** Warna avatar (ARGB int). */
    val color: Int = 0xFF8B5CF6.toInt()
)
