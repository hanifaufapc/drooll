// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

/** Mencatat urutan pemakaian tab dan memilih tab yang dibongkar saat Hemat RAM menyala. */
class TabMemoryManager<T> {

    /** Dari yang paling lama tidak dipakai sampai yang terakhir dibuka. */
    private val order = LinkedHashSet<T>()

    fun onOpened(tab: T) {
        order.remove(tab)
        order.add(tab)
    }

    /**
     * Tab yang harus dibongkar supaya paling banyak [limit] tab hidup, dari yang paling lama tidak dipakai.
     *
     * @param alive tab yang punya WebView, termasuk yang sebentar lagi dibuat.
     * @param isProtected tab yang tidak boleh dibongkar (Mode Login). Tab ini tetap dihitung dalam batas,
     *   jadi jumlah tab hidup bisa melebihi [limit] bila semua sisanya dilindungi.
     */
    fun evictions(alive: Collection<T>, current: T, limit: Int, isProtected: (T) -> Boolean): List<T> {
        val excess = alive.size - limit
        if (excess <= 0) return emptyList()
        return alive.filter { it != current && !isProtected(it) }
            .sortedBy { order.indexOf(it) } // Yang belum pernah dibuka (-1) lebih dulu.
            .take(excess)
    }
}
