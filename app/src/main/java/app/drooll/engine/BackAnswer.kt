// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

/** Jawaban `window.__droollBack()` berupa titik `[x,y]`, sebagai pecahan dari lebar dan tinggi halaman. */
object BackAnswer {

    fun pointOf(json: String?): Pair<Float, Float>? {
        val parts = json?.trim()?.takeIf { it.startsWith("[") && it.endsWith("]") }
            ?.drop(1)?.dropLast(1)?.split(',')?.mapNotNull { it.trim().toFloatOrNull() }
        // Jawabannya datang dari halaman, jadi titik di luar halaman diabaikan.
        return parts?.takeIf { it.size == 2 && it.all { value -> value in 0f..1f } }?.let { (x, y) -> x to y }
    }
}
