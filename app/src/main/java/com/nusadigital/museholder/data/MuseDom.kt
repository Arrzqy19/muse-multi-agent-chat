package com.nusadigital.museholder.data

import org.json.JSONObject

/**
 * JavaScript untuk mengotomasi chat web Muse di dalam WebView (relay Ruang Kerja).
 *
 * PENTING: Muse tidak menyediakan API publik dan struktur DOM web-nya bisa
 * berubah sewaktu-waktu. Karena itu semua pencarian elemen memakai BEBERAPA
 * selector kandidat; kalau tidak ada yang cocok, fungsi mengembalikan error
 * yang jelas (bukan balasan palsu). Relay di aplikasi selalu menampilkan
 * error itu dengan nama akun yang gagal.
 *
 * Semua fungsi mengembalikan string JSON, mis. {"ok":true,"text":"..."}
 * atau {"ok":false,"error":"..."}.
 */
object MuseDom {

    /** URL yang dibuka untuk login dan workspace Muse. */
    const val MUSE_HOME_URL = "https://muse.ai/"

    private val INPUT_SELECTORS = listOf(
        "textarea",
        "div[contenteditable=\"true\"]",
        "textarea[placeholder]",
        "[data-testid*=\"input\"]",
        "[data-testid*=\"composer\"]",
        "input[type=\"text\"]"
    )

    private val SEND_SELECTORS = listOf(
        "button[type=\"submit\"]",
        "button[aria-label*=\"Send\" i]",
        "button[aria-label*=\"Kirim\" i]",
        "button[data-testid*=\"send\"]",
        "form button"
    )

    private val MESSAGE_SELECTORS = listOf(
        "[data-testid*=\"message\"]",
        "[data-message-id]",
        "article",
        "[role=\"article\"]",
        ".message",
        "[class*=\"message\"]"
    )

    private fun jsString(value: String): String = JSONObject.quote(value)

    /** JS: cari kolom input chat. Hasil: {"ok":true,"kind":"textarea"|"contenteditable"} */
    fun findInputJs(): String = """
        (function() {
          var selectors = ${jsArray(INPUT_SELECTORS)};
          for (var i = 0; i < selectors.length; i++) {
            var els = document.querySelectorAll(selectors[i]);
            for (var j = 0; j < els.length; j++) {
              var el = els[j];
              if (!el || el.disabled) continue;
              var r = el.getBoundingClientRect();
              if (r.width < 50 || r.height < 20) continue;
              var kind = (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT')
                ? 'textarea' : 'contenteditable';
              return JSON.stringify({ok: true, kind: kind, selector: selectors[i]});
            }
          }
          return JSON.stringify({ok: false, error: 'input_not_found'});
        })();
    """.trimIndent()

    /**
     * JS: deteksi keadaan halaman — apakah ini chat Muse, halaman landing
     * (sudah keluar / belum masuk), atau tidak diketahui.
     * Hasil: {"state":"chat"|"landing"|"unknown"}
     *
     * Dipakai relay sebelum mengirim pesan: kalau yang tampil halaman
     * landing ("Muse dari Meta — Dapatkan di Play Store"), berarti sesi
     * akun sudah keluar, jadi relay berhenti dengan pesan itu — bukan
     * dengan input_not_found yang membingungkan.
     */
    fun detectPageStateJs(): String = """
        (function() {
          var bodyText = document.body ? (document.body.innerText || '') : '';
          var lower = bodyText.toLowerCase();
          var inputSelectors = ${jsArray(INPUT_SELECTORS)};
          for (var i = 0; i < inputSelectors.length; i++) {
            var els = document.querySelectorAll(inputSelectors[i]);
            for (var j = 0; j < els.length; j++) {
              var el = els[j];
              if (!el || el.disabled) continue;
              var r = el.getBoundingClientRect();
              if (r.width >= 50 && r.height >= 20) {
                return JSON.stringify({state: 'chat'});
              }
            }
          }
          var landingMarkers = [
            'dapatkan di play store',
            'muse dari meta',
            'download on the app store',
            'get it on google play'
          ];
          for (var k = 0; k < landingMarkers.length; k++) {
            if (lower.indexOf(landingMarkers[k]) !== -1) {
              return JSON.stringify({state: 'landing'});
            }
          }
          var btns = document.querySelectorAll('button, a');
          for (var b = 0; b < btns.length; b++) {
            var t = (btns[b].innerText || '').trim().toLowerCase();
            if (t === 'masuk' || t === 'sign in' || t === 'log in' ||
                t === 'sign in with google' || t === 'continue with google' ||
                t === 'lanjutkan dengan google') {
              var br = btns[b].getBoundingClientRect();
              if (br.width > 20 && br.height > 10) {
                return JSON.stringify({state: 'landing'});
              }
            }
          }
          return JSON.stringify({state: 'unknown'});
        })();
    """.trimIndent()

    /** JS: isi input dengan [text] lalu kirim (klik tombol kirim / tekan Enter). */
    fun sendMessageJs(text: String): String {
        val safe = jsString(text)
        return """
        (function() {
          var inputSelectors = ${jsArray(INPUT_SELECTORS)};
          var sendSelectors = ${jsArray(SEND_SELECTORS)};
          var input = null, kind = '';
          outer:
          for (var i = 0; i < inputSelectors.length; i++) {
            var els = document.querySelectorAll(inputSelectors[i]);
            for (var j = 0; j < els.length; j++) {
              var el = els[j];
              if (!el || el.disabled) continue;
              var r = el.getBoundingClientRect();
              if (r.width < 50 || r.height < 20) continue;
              input = el;
              kind = (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT')
                ? 'textarea' : 'contenteditable';
              break outer;
            }
          }
          if (!input) return JSON.stringify({ok: false, error: 'input_not_found'});
          var msg = $safe;
          try {
            if (kind === 'textarea') {
              var setter = Object.getOwnPropertyDescriptor(
                window.HTMLTextAreaElement.prototype, 'value').set;
              setter.call(input, msg);
              input.dispatchEvent(new Event('input', {bubbles: true}));
            } else {
              input.focus();
              document.execCommand('selectAll', false, null);
              document.execCommand('insertText', false, msg);
              input.dispatchEvent(new Event('input', {bubbles: true}));
            }
          } catch (e) {
            return JSON.stringify({ok: false, error: 'set_text_failed: ' + e});
          }
          for (var k = 0; k < sendSelectors.length; k++) {
            var btns = document.querySelectorAll(sendSelectors[k]);
            for (var b = 0; b < btns.length; b++) {
              var btn = btns[b];
              if (!btn || btn.disabled) continue;
              var br = btn.getBoundingClientRect();
              if (br.width < 8 || br.height < 8) continue;
              btn.click();
              return JSON.stringify({ok: true, via: 'button', selector: sendSelectors[k]});
            }
          }
          var ev = new KeyboardEvent('keydown', {key: 'Enter', code: 'Enter', bubbles: true});
          input.dispatchEvent(ev);
          return JSON.stringify({ok: true, via: 'enter'});
        })();
        """.trimIndent()
    }

    /**
     * JS: baca balasan asisten terbaru. [previousText] adalah teks balasan
     * terakhir yang sudah dicatat (untuk mendeteksi yang baru).
     * Hasil: {"ok":true,"text":"..."} atau {"ok":false,"error":"..."}.
     */
    fun readLastReplyJs(previousText: String): String {
        val safePrev = jsString(previousText)
        return """
        (function() {
          var prev = $safePrev;
          var selectors = ${jsArray(MESSAGE_SELECTORS)};
          var candidates = [];
          for (var i = 0; i < selectors.length; i++) {
            var els = document.querySelectorAll(selectors[i]);
            for (var j = 0; j < els.length; j++) {
              var t = (els[j].innerText || '').trim();
              if (t.length > 20) candidates.push(t);
            }
          }
          if (candidates.length === 0) {
            return JSON.stringify({ok: false, error: 'no_messages_found'});
          }
          var last = candidates[candidates.length - 1];
          if (prev && last === prev) {
            return JSON.stringify({ok: true, text: '', isNew: false});
          }
          return JSON.stringify({ok: true, text: last, isNew: true});
        })();
        """.trimIndent()
    }

    /** JS: coba baca email akun dari halaman (best-effort). */
    fun readAccountEmailJs(): String = """
        (function() {
          var text = document.body ? document.body.innerText : '';
          var m = text.match(/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/);
          return JSON.stringify({ok: true, email: m ? m[0] : ''});
        })();
    """.trimIndent()

    private fun jsArray(items: List<String>): String {
        return "[" + items.joinToString(",") { jsString(it) } + "]"
    }

    /**
     * Decode hasil evaluateJavascript. JS di atas mengembalikan
     * JSON.stringify(...), jadi hasilnya adalah sebuah string JSON
     * (dengan tanda kutip luar dan escape). Fungsi ini mengembalikan
     * string JSON aslinya, atau null kalau tidak bisa dibaca.
     */
    fun decodeJsResult(result: String?): String? {
        if (result.isNullOrBlank()) return null
        return try {
            val value = org.json.JSONTokener(result.trim()).nextValue()
            value as? String
        } catch (_: Exception) {
            null
        }
    }
}
