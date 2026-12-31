// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import app.drooll.engine.TabTap.IGNORE
import app.drooll.engine.TabTap.REFRESH_FEED
import app.drooll.engine.TabTap.RELOAD_PAGE
import app.drooll.engine.TabTap.SWITCH
import org.junit.Assert.assertEquals
import org.junit.Test

class TabTapHandlerTest {

    private var now = 0L
    private val handler = TabTapHandler { now }

    private fun tap(at: Long, active: Boolean = true, login: Boolean = false): TabTap {
        now = at
        return handler.onTap(active, login)
    }

    @Test
    fun inactiveTabOnlySwitches() {
        assertEquals(SWITCH, tap(0, active = false))
        assertEquals(SWITCH, tap(100, active = false)) // Pindah tab cepat tidak pernah ditahan.
        assertEquals(SWITCH, tap(5_000, active = false, login = true))
    }

    @Test
    fun activeTabRefreshesOnFirstTap() = assertEquals(REFRESH_FEED, tap(0))

    @Test
    fun repeatedTapsAreDebounced() {
        assertEquals(REFRESH_FEED, tap(1_000))
        assertEquals(IGNORE, tap(1_200))
        assertEquals(IGNORE, tap(1_799)) // Dihitung dari muat ulang terakhir, bukan ketukan terakhir.
        assertEquals(REFRESH_FEED, tap(1_800))
    }

    @Test
    fun doubleTapWhileSwitchingDoesNotRefresh() {
        assertEquals(SWITCH, tap(0, active = false))
        assertEquals(IGNORE, tap(300))
        assertEquals(REFRESH_FEED, tap(900))
    }

    @Test
    fun loginModeReloadsCurrentPage() {
        assertEquals(RELOAD_PAGE, tap(0, login = true))
        assertEquals(IGNORE, tap(500, login = true))
        assertEquals(RELOAD_PAGE, tap(800, login = true))
    }
}
