package com.nusadigital.museholder.data

import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * Menyimpan dan memulihkan cookie WebView per akun.
 *
 * WebView Android memakai satu CookieManager global per proses, jadi dua sesi
 * Muse tidak bisa aktif bersamaan begitu saja. Cara kerja aplikasi ini:
 * sebelum membuka suatu akun, semua cookie dihapus lalu hanya cookie akun
 * itu yang dipulihkan — jadi tiap akun selalu dibuka dengan sesinya sendiri
 * dan sesi antar akun tidak pernah tercampur.
 *
 * Cookie hanya disimpan lokal (Room) dan tidak pernah dikirim ke mana pun
 * kecuali ke muse.ai / Google saat WebView akun itu dibuka.
 */
object CookieHelper {

    /** URL yang cookie-nya diambil saat menyimpan sesi. */
    private val COOKIE_URLS = listOf(
        "https://muse.ai",
        "https://www.muse.ai",
        "https://accounts.google.com",
        "https://www.google.com"
    )

    private const val MUSE_HOST = "muse.ai"

    /**
     * Ambil semua cookie untuk URL di atas dan kembalikan sebagai JSON.
     * Format: [{"url": "...", "cookie": "a=b; c=d"}, ...]
     */
    fun snapshot(): String {
        val cm = CookieManager.getInstance()
        val arr = JSONArray()
        for (url in COOKIE_URLS) {
            val raw = try {
                cm.getCookie(url)
            } catch (_: Exception) {
                null
            }
            if (!raw.isNullOrBlank()) {
                arr.put(JSONObject().put("url", url).put("cookie", raw))
            }
        }
        return arr.toString()
    }

    /** Apakah snapshot ini berisi setidaknya satu cookie untuk muse.ai. */
    fun looksLikeMuseSession(snapshotJson: String): Boolean {
        if (snapshotJson.isBlank()) return false
        return try {
            val arr = JSONArray(snapshotJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val url = obj.optString("url", "")
                val cookie = obj.optString("cookie", "")
                if (url.contains(MUSE_HOST) && cookie.isNotBlank()) return true
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    /** Hapus semua cookie, lalu pulihkan cookie dari snapshot. */
    fun restore(snapshotJson: String, onDone: () -> Unit = {}) {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            try {
                val arr = JSONArray(snapshotJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val url = obj.optString("url", "")
                    val cookie = obj.optString("cookie", "")
                    if (url.isNotBlank() && cookie.isNotBlank()) {
                        // Satu string cookie bisa berisi beberapa pasangan
                        // "a=b; c=d" — setCookie menerima format itu.
                        cm.setCookie(url, cookie)
                    }
                }
            } catch (_: Exception) {
                // Snapshot rusak: biarkan cookie kosong (akun dianggap keluar).
            }
            cm.flush()
            onDone()
        }
    }

    /** Hapus semua cookie WebView. */
    fun clearAll(onDone: () -> Unit = {}) {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            cm.flush()
            onDone()
        }
    }
}
