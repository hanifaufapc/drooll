<p align="center">
  <img src="docs/banner.png" alt="Drooll: empat aplikasi, satu layar. Ilustrasi empat tab untuk TikTok, Instagram Reels, YouTube Shorts, dan Facebook Reels.">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/versi-1.0-FF5277?style=flat-square" alt="Versi 1.0">
  <img src="https://img.shields.io/badge/Android-8.0%2B-1f1f23?style=flat-square&logo=android&logoColor=white" alt="Android 8.0 ke atas">
  <img src="https://img.shields.io/badge/Kotlin-1f1f23?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/APK-di%20bawah%201%20MB-1f1f23?style=flat-square" alt="APK di bawah 1 MB">
</p>

<p align="center">
  <a href="../../releases/latest"><b>Unduh APK</b></a> ·
  <a href="#cara-pakai">Cara pakai</a> ·
  <a href="#privasi">Privasi</a> ·
  <a href="#lisensi">Lisensi</a>
</p>

Drooll adalah aplikasi Android untuk menonton video pendek dari empat platform tanpa berpindah aplikasi. Setiap tab
membuka situs mobile resmi platformnya di dalam WebView yang dikunci pada feed: tidak ada pencarian, pesan, atau tombol
yang melompat ke aplikasi lain.

## Fitur

| | |
| --- | --- |
| **Empat feed, satu layar** | TikTok, Instagram Reels, YouTube Shorts, dan Facebook Reels, masing-masing di tabnya sendiri. |
| **Pindah tab tanpa menunggu** | Tab lain disiapkan di latar belakang. Hemat RAM membatasinya menjadi dua tab untuk HP dengan memori kecil. |
| **Terkunci di feed** | Pencarian, pesan, dan tautan ke aplikasi lain diblokir. Profil kreator bisa diizinkan per platform. |
| **Waktu Tonton** | Mencatat lama menonton hari ini terhadap target 12 jam. Videonya tidak pernah dihentikan. |
| **Region feed** | Default, Indonesia, Amerika Serikat, Jepang, atau Korea. Paling terasa di YouTube Shorts. |
| **Tampilan** | Tema terang, gelap, atau ikut sistem, dalam bahasa Indonesia dan Inggris. |

## Pasang

1. Unduh APK dari halaman [Releases](../../releases/latest).
2. Buka berkasnya di HP, lalu izinkan pemasangan dari sumber tersebut bila Android memintanya.
3. Buka Drooll. Bila sebuah platform mewajibkan login, tombolnya muncul di tab itu.

## Cara pakai

| Gerakan | Hasil |
| --- | --- |
| Ketuk ikon tab | Pindah ke feed itu |
| Ketuk tab yang sedang aktif | Muat ulang feed |
| Tahan ikon tab 2 detik | Nyalakan atau matikan Mode Login |
| Ketuk ikon di kanan atas | Buka Pengaturan |
| Tekan Back dua kali | Keluar dari aplikasi |

Instagram selalu mulai tanpa suara. Ketuk videonya sekali untuk menyalakannya.

## Privasi

- **Izin:** hanya internet. Situs di dalam Drooll tidak bisa memakai kamera, mikrofon, atau lokasi.
- **Login:** dilakukan langsung di situs resmi platform. Sesinya tersimpan di HP, tidak ikut dicadangkan, dan bisa
  dihapus dari Pengaturan.
- **Data:** Drooll tidak punya server atau analitik sendiri. Setiap platform tetap bisa mencatat aktivitasmu, seperti
  saat situsnya dibuka di browser.

## Cara kerja

```mermaid
flowchart LR
    A[Klik atau geser] --> B[guard_core.js<br>menahan klik dan rute di halaman]
    B --> C[UrlGuard.kt<br>memeriksa setiap navigasi]
    C -->|diizinkan| D[Feed]
    C -->|dilarang| E[Diblokir]
    P[Platform.kt<br>aturan per situs] -.-> B
    P -.-> C
```

Batas keamanannya ada di sisi Kotlin. Lapisan JavaScript hanya mencegah halaman terlarang sempat terbuka. Karena
bergantung pada situs aslinya, Drooll bisa perlu disesuaikan bila sebuah platform mengubah tampilannya.

## Lisensi

[MIT](LICENSE) © 2026 **kovenk**. Kodenya bebas dipakai, diubah, dan disebarkan, asalkan pemberitahuan hak cipta dan teks
lisensinya tetap disertakan.

## Penafian

Drooll adalah proyek tidak resmi dan tidak berafiliasi dengan TikTok, Instagram, YouTube, atau Facebook. Nama dan logo
setiap platform adalah milik pemiliknya masing-masing.
