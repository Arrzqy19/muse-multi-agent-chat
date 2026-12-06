package com.nusadigital.museholder.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/**
 * Cek status sesi akun (untuk tombol Refresh), best-effort.
 *
 * Caranya: kirim GET ke https://muse.ai/ dengan cookie akun itu (via OkHttp).
 * - Kalau server mengarahkan ke halaman login -> sesi dianggap sudah keluar.
 * - Kalau kembali 200 -> sesi dianggap masih aktif.
 *
 * Ini pemeriksaan ringan; Muse adalah SPA sehingga hasil 200 tidak selalu
 * menjamin sesi masih berlaku. Status "Aktif" di aplikasi berarti sesi
 * terakhir kali terverifikasi dengan cara ini.
 */
object SessionChecker {

    private fun cookiesFromSnapshot(snapshotJson: String): List<Cookie> {
        val out = mutableListOf<Cookie>()
        try {
            val arr = JSONArray(snapshotJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val url = obj.optString("url", "")
                val raw = obj.optString("cookie", "")
                val httpUrl = url.toHttpUrlOrNull() ?: continue
                for (pair in raw.split(";")) {
                    val trimmed = pair.trim()
                    if (trimmed.isEmpty() || !trimmed.contains("=")) continue
                    val name = trimmed.substringBefore("=").trim()
                    val value = trimmed.substringAfter("=", "").trim()
                    if (name.isEmpty()) continue
                    val cookie = Cookie.Builder()
                        .name(name)
                        .value(value)
                        .domain(httpUrl.host)
                        .path("/")
                        .build()
                    out.add(cookie)
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    /** true jika sesi akun ini tampaknya masih aktif. */
    suspend fun isSessionAlive(snapshotJson: String): Boolean {
        if (!CookieHelper.looksLikeMuseSession(snapshotJson)) return false
        val cookies = cookiesFromSnapshot(snapshotJson)
        if (cookies.isEmpty()) return false
        return withContext(Dispatchers.IO) {
            try {
                val jar = object : CookieJar {
                    override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<Cookie>) {}
                    override fun loadForRequest(url: okhttp3.HttpUrl): List<Cookie> = cookies
                }
                val client = OkHttpClient.Builder()
                    .cookieJar(jar)
                    .followRedirects(false)
                    .followSslRedirects(false)
                    .build()
                val req = Request.Builder()
                    .url("https://muse.ai/")
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
                            "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
                    )
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isRedirect) {
                        val loc = resp.header("Location", "") ?: ""
                        // Diarahkan ke login -> sesi habis.
                        !(loc.contains("login", ignoreCase = true) ||
                            loc.contains("accounts.google", ignoreCase = true) ||
                            loc.contains("signin", ignoreCase = true))
                    } else {
                        resp.code == 200
                    }
                }
            } catch (_: Exception) {
                // Tidak bisa memeriksa (mis. offline): jangan ubah status.
                // Kembalikan true agar Refresh tidak menandai keluar hanya
                // karena jaringan bermasalah; lastActiveAt tidak di-update
                // oleh pemanggil bila pemeriksaan gagal total.
                true
            }
        }
    }
}
