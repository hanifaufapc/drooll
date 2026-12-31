// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import app.drooll.data.Platform

/**
 * Menentukan kapan Mode Login sudah tidak diperlukan. Selama mode itu menyala, situs tampil apa adanya
 * (menu bawah, ajakan membuka aplikasi), jadi mode dimatikan sendiri begitu urusan login selesai.
 */
enum class LoginProgress {
    /** Masih mengisi formulir, kode 2FA, atau halaman "simpan info login". */
    PENDING,

    /** Akun sudah masuk dan halaman login sudah dilewati. */
    LOGGED_IN,

    /** Halaman login ditinggalkan dan feed terbuka tanpa akun. */
    LEFT_AS_GUEST,
    ;

    companion object {
        /** @param cookies isi header Cookie untuk situs [platform], mis. "a=1; b=2". */
        fun of(platform: Platform, url: String, cookies: String?): LoginProgress {
            if (!UrlGuard.isOnSite(platform, url)) return PENDING
            val isFeed = UrlGuard.isFeed(platform, url)
            return when {
                // Daftar halaman tujuan, bukan daftar halaman login: situs bisa sudah memberi cookie sesi selagi
                // masih menampilkan verifikasi, persetujuan, atau langkah lain yang alamatnya belum kita kenal.
                !isFeed && UrlGuard.pathOf(url) !in LANDING_PATHS -> PENDING
                hasSession(platform, cookies) -> LOGGED_IN
                isFeed -> LEFT_AS_GUEST
                else -> PENDING
            }
        }

        /** Beranda, tujuan situs setelah login bila bukan feed. */
        private val LANDING_PATHS = setOf("/", "/home.php")

        private fun hasSession(platform: Platform, cookies: String?) = cookies.orEmpty().split(';').any {
            it.substringBefore('=').trim() == platform.sessionCookie && it.substringAfter('=', "").trim(' ', '"').isNotEmpty()
        }
    }
}
