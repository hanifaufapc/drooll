// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

/**
 * Membatasi pemulihan otomatis ke feed. Situs yang terus mengalihkan ke halaman terlarang akan
 * membuat feed dimuat ulang tanpa henti; setelah [MAX_RECOVERIES] kali, pemanggil harus menyerah.
 *
 * @param clock waktu monoton dalam milidetik.
 */
class RecoveryLimiter(private val clock: () -> Long) {

    private val recent = ArrayDeque<Long>()

    /** True bila satu pemulihan lagi masih boleh dilakukan; pemulihan itu langsung dihitung. */
    fun tryRecover(): Boolean {
        val now = clock()
        while (recent.isNotEmpty() && now - recent.first() >= WINDOW_MS) recent.removeFirst()
        if (recent.size >= MAX_RECOVERIES) return false
        recent.addLast(now)
        return true
    }

    companion object {
        const val MAX_RECOVERIES = 3
        const val WINDOW_MS = 45_000L
    }
}
