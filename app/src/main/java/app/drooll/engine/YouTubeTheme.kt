// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

/**
 * YouTube mencatat "perangkat memakai tema gelap" sebagai satu bit di dalam angka heksadesimal f6 pada cookie PREF.
 * Bit lain (mis. tema yang dipilih pengguna sendiri di akun YouTube) dan isi cookie lainnya tidak disentuh.
 */
object YouTubeTheme {

    const val URL = "https://m.youtube.com/"
    private const val DEVICE_IS_DARK = 0x40000000L
    private const val ATTRIBUTES = "; Domain=.youtube.com; Path=/; Max-Age=63072000; Secure"

    /** Cookie yang harus dipasang supaya halaman berikutnya sesuai tema, atau null bila sudah sesuai. */
    fun cookieFor(cookies: String?, dark: Boolean): String? {
        val pref = cookies?.split("; ")?.firstOrNull { it.startsWith("PREF=") }?.removePrefix("PREF=").orEmpty()
        val fields = pref.split("&").filterTo(mutableListOf()) { it.isNotEmpty() }
        val index = fields.indexOfFirst { it.startsWith("f6=") }
        val old = if (index < 0) 0L else fields[index].removePrefix("f6=").toLongOrNull(16) ?: return null
        val new = if (dark) old or DEVICE_IS_DARK else old and DEVICE_IS_DARK.inv()
        if (new == old) return null
        if (index >= 0) fields.removeAt(index)
        if (new != 0L) fields += "f6=" + new.toString(16)
        return "PREF=" + fields.joinToString("&") + ATTRIBUTES
    }
}
