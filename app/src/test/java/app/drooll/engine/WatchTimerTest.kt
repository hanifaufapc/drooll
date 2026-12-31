// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import app.drooll.engine.WatchTimer.Companion.GOAL_MS
import app.drooll.engine.WatchTimer.Companion.MINUTE_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class WatchTimerTest {

    private var uptime = 5_000_000L
    private var date = LocalDateTime.of(2027, 1, 1, 8, 0)
    private var stored: WatchDay? = null
    private var timer = create()

    private fun create() = WatchTimer({ uptime }, { date }, { stored }, { stored = it })

    private fun pass(minutes: Long) {
        uptime += minutes * MINUTE_MS
        date = date.plusMinutes(minutes)
    }

    private fun watch(minutes: Long) {
        timer.resume()
        pass(minutes)
        timer.pause()
    }

    private fun assertMinutes(minutes: Long) = assertEquals(minutes * MINUTE_MS, timer.today)

    @Test
    fun onlyForegroundTimeCounts() {
        pass(5)
        assertMinutes(0)
        watch(3)
        pass(60) // Layar mati, aplikasi lain, atau halaman Settings.
        watch(4)
        assertMinutes(7)
    }

    @Test
    fun repeatedCallsAreHarmless() {
        timer.resume()
        pass(2)
        timer.resume()
        timer.checkpoint()
        pass(1)
        assertMinutes(3)
        timer.pause()
        pass(9)
        timer.pause()
        assertMinutes(3)
    }

    @Test
    fun totalSurvivesExitAndProcessDeath() {
        watch(90)
        timer = create()
        assertMinutes(90)
        timer.resume()
        pass(10)
        timer.checkpoint()
        pass(1) // Dimatikan tanpa sempat pause(): hanya sejak checkpoint terakhir yang hilang.
        timer = create()
        assertMinutes(100)
    }

    @Test
    fun startsOverAtMidnight() {
        watch(60)
        date = LocalDateTime.of(2027, 1, 1, 23, 50)
        watch(25)
        assertMinutes(15)
        date = date.plusDays(1)
        assertMinutes(0)
        timer = create()
        assertMinutes(0)
    }

    @Test
    fun changingThePhoneClockAddsNothing() {
        timer.resume()
        pass(5)
        date = date.plusHours(6)
        assertMinutes(5)
    }

    @Test
    fun goalIsAnnouncedOncePerDay() {
        date = LocalDateTime.of(2027, 1, 1, 0, 0)
        watch(12 * 60 - 1)
        assertFalse(timer.takeGoalReached())
        watch(1)
        assertEquals(GOAL_MS, timer.today)
        assertTrue(timer.takeGoalReached())
        assertFalse(timer.takeGoalReached())
        timer = create()
        assertFalse(timer.takeGoalReached())
        date = LocalDateTime.of(2027, 1, 2, 0, 0)
        watch(12 * 60)
        assertTrue(timer.takeGoalReached())
    }

    @Test
    fun resetClearsTodayOnly() {
        watch(30)
        timer.resume()
        pass(5)
        timer.reset() // Juga saat sedang berjalan.
        pass(2)
        assertMinutes(2)
    }
}
