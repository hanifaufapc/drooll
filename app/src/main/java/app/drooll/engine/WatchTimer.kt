// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import java.time.LocalDateTime
import java.time.temporal.ChronoField

/** Catatan satu hari. [goalShown] mencegah ucapan target tercapai muncul dua kali. */
data class WatchDay(val epochDay: Long, val millis: Long = 0L, val goalShown: Boolean = false)

/**
 * Mengukur waktu tonton per hari (menurut jam HP) terhadap target [GOAL_MS]. Hanya berjalan di antara
 * [resume] dan [pause], yaitu selama MainActivity tampil. Tidak pernah menghentikan atau menyela video.
 *
 * @param clock waktu monoton dalam milidetik, supaya mengubah jam HP tidak menambah durasi.
 */
class WatchTimer(
    private val clock: () -> Long,
    private val now: () -> LocalDateTime,
    load: () -> WatchDay?,
    private val save: (WatchDay) -> Unit,
) {
    private var day = load() ?: WatchDay(now().toLocalDate().toEpochDay())
    private var startedAt: Long? = null

    val today: Long
        get() {
            update()
            return day.millis
        }

    fun resume() {
        if (startedAt == null) startedAt = clock()
    }

    fun pause() {
        checkpoint()
        startedAt = null
    }

    /** Menyimpan hitungan sejauh ini, supaya tidak hilang bila Android mematikan proses. */
    fun checkpoint() {
        update()
        save(day)
    }

    /** True sekali saja setiap hari, saat target sudah tercapai. */
    fun takeGoalReached(): Boolean {
        if (today < GOAL_MS || day.goalShown) return false
        day = day.copy(goalShown = true)
        save(day)
        return true
    }

    fun reset() {
        update()
        day = WatchDay(day.epochDay)
        save(day)
    }

    private fun update() {
        val time = clock()
        val added = startedAt?.let { time - it } ?: 0L
        if (startedAt != null) startedAt = time
        val date = now()
        val epochDay = date.toLocalDate().toEpochDay()
        day = if (epochDay == day.epochDay) {
            day.copy(millis = day.millis + added)
        } else {
            // Menonton melewati tengah malam: hanya bagian setelah pukul 00.00 yang masuk hari ini.
            WatchDay(epochDay, minOf(added, date.getLong(ChronoField.MILLI_OF_DAY)))
        }
    }

    companion object {
        const val MINUTE_MS = 60_000L
        const val GOAL_HOURS = 12
        const val GOAL_MS = GOAL_HOURS * 60 * MINUTE_MS
    }
}
