// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

enum class TabTap {
    /** Pindah ke tab ini tanpa memuat ulang. */
    SWITCH,

    /** Muat URL feed utama, dari feed maupun dari profil. */
    REFRESH_FEED,

    /** Muat ulang halaman yang sedang tampil, supaya proses login tidak terpental ke feed. */
    RELOAD_PAGE,

    /** Ketukan ganda yang tidak disengaja. */
    IGNORE,
}

/** Menentukan arti ketukan pada ikon tab. */
class TabTapHandler(private val clock: () -> Long) {

    private var lastTap: Long? = null

    fun onTap(isActive: Boolean, isLoginMode: Boolean): TabTap {
        val now = clock()
        val previous = lastTap
        if (!isActive) {
            // Dicatat juga, supaya mengetuk dua kali saat pindah tab tidak langsung memuat ulang.
            lastTap = now
            return TabTap.SWITCH
        }
        if (previous != null && now - previous < DEBOUNCE_MS) return TabTap.IGNORE
        lastTap = now
        return if (isLoginMode) TabTap.RELOAD_PAGE else TabTap.REFRESH_FEED
    }

    companion object {
        const val DEBOUNCE_MS = 800L
    }
}
