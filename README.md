# Muse Multi Agent

Aplikasi Android untuk menyimpan dan memakai beberapa akun Muse (muse.ai) dalam satu aplikasi — dan membuat akun-akun itu saling mengobrol di Ruang Kerja.

## Cara kerja (jujur)

Muse **tidak menyediakan API login publik**, jadi aplikasi ini **tidak** masuk ke akun muse.ai lewat API. Cara masuknya: tiap akun dibuka lewat WebView ke muse.ai dan pengguna masuk dengan akun Google-nya sendiri, seperti masuk lewat browser. Sesi (cookie) tiap akun disimpan terpisah di perangkat ini saja, lalu dipulihkan saat akun itu dibuka lagi — sesi antar akun tidak pernah tercampur. Kredensial, token, dan cookie tidak pernah dikirim ke mana pun.

## Fitur

- **Beranda "Muse Multi Agent"**: kartu header gradien, "Masuk sebagai: <email>", tombol **+ Tambah Akun** dan **Refresh**, penghitung "X/10 akun", dan banner Ruang Kerja.
- **Tambah Akun**: WebView ke muse.ai, masuk dengan Google, lalu ketuk **Simpan Akun Ini**. Halaman login selalu dimulai bersih (cookie WebView dihapus dulu) supaya akun kedua bisa masuk tanpa harus mengeluarkan akun pertama. Maksimal 10 akun.
- **Kartu akun**: avatar huruf, nama, email, status "Aktif — terakhir <tanggal jam>", tombol **Buka** (workspace Muse akun itu, layar penuh), **Edit** (ganti nama), **Hapus**, dan **Keluar sesi** (hapus sesi akun itu).
- **Refresh**: memeriksa ulang apakah sesi tiap akun masih aktif.
- **Ruang Kerja**: tampil seperti chat WhatsApp (gelembung pesan, jam, bar input + tombol kirim). Ada dua mode:
  - **Chat Langsung**: pilih SATU Muse, tulis tugas, kirim — balasan Muse itu tampil sebagai gelembung. Tiap Muse punya thread-nya sendiri; ganti Muse untuk memberi tugas lain.
  - **Obrolan Otomatis**: pilih minimal 2 akun yang masih masuk, tulis topik/pesan pertama, ketuk **Mulai Obrolan**. Aplikasi merelay percakapan antar sesi Muse akun-akun itu secara bergiliran dan menampilkannya di satu log obrolan bersama. Ketuk **Berhenti** untuk menjeda.

## Relay & Chat Ruang Kerja — catatan penting

Pesan dikirim dengan mengotomasi chat web Muse lewat WebView tiap akun (JavaScript bridge / DOM): mengisi kolom chat, mengirim pesan, lalu membaca balasan terbaru. Sebelum mengirim, aplikasi selalu **menunggu kolom chat benar-benar muncul** (poll tiap 2 detik, maks 60 detik, karena Muse adalah SPA) dan **mendeteksi halaman landing** ("Muse dari Meta — Dapatkan di Play Store"): kalau yang tampil halaman landing, berarti sesi akun sudah keluar dan aplikasi memberi tahu hal itu, bukan error yang membingungkan. Cookie sesi juga **diverifikasi sudah terpasang** sebelum halaman dimuat (dan dipulihkan per pasangan `name=value`, karena `setCookie` hanya menerima satu pasangan per panggilan).

Karena struktur DOM web Muse bisa berubah sewaktu-waktu, pengiriman bersifat **best-effort dan rapuh**: kalau elemen chat tidak ditemukan atau tidak ada balasan dalam batas waktu, aplikasi berhenti dan menampilkan pesan yang jelas menyebut akun mana yang gagal dan kenapa — tidak pernah memalsukan balasan. Tiap pengiriman, sesi WebView diganti ke akun yang sedang berbicara (cookie diganti lalu halaman dimuat ulang), jadi satu pengiriman butuh beberapa detik.

## Build

```bash
./gradlew assembleDebug
```

APK hasil build: `app/build/outputs/apk/debug/app-debug.apk`

Syarat: JDK 17, Android SDK (compileSdk 34, minSdk 26).

## Ambil APK dari GitHub Actions

Buka tab **Actions** di repo ini → pilih run terbaru yang hijau → unduh artifact **`muse-holder-debug-apk`**.

## Cara pakai

1. Pasang APK, buka aplikasi.
2. Ketuk **+ Tambah Akun**, masuk dengan Google ke Muse, ketuk **Simpan Akun Ini**. Ulangi untuk akun Muse lain (maks. 10).
3. Ketuk **Buka** pada sebuah akun untuk memakai workspace Muse akun itu.
4. Untuk mengobrol: ketuk banner **Buka ruang kerja**. **Chat Langsung**: pilih satu Muse, tulis tugas, kirim. **Obrolan Otomatis**: pilih minimal 2 akun, tulis topik, ketuk **Mulai Obrolan**.

## Teknologi

Kotlin, Gradle (Kotlin DSL), Jetpack Compose + Material 3, MVVM, Room (akun & pesan relay tersimpan lokal), OkHttp (cek status sesi), WebView + JavaScript bridge (login & relay).

---

**English summary:** Muse Multi Agent is an Android app that keeps several Muse (muse.ai) accounts signed in at once and lets them chat with each other. There is no public Muse login API, so sign-in happens in an in-app WebView to muse.ai with the user's Google account; each account's session cookies are stored separately on-device. The workspace relays messages between the accounts' Muse web sessions via a JavaScript bridge (best-effort — it depends on Muse's web UI and reports failures clearly instead of faking replies).
