// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import app.drooll.data.Platform
import app.drooll.data.Platform.FACEBOOK
import app.drooll.data.Platform.INSTAGRAM
import app.drooll.data.Platform.TIKTOK
import app.drooll.data.Platform.YOUTUBE
import org.junit.Assert.assertEquals
import org.junit.Test

class TabMemoryManagerTest {

    private val manager = TabMemoryManager<Platform>()
    private val alive = mutableSetOf<Platform>()

    /** Meniru MainActivity: buka tab, bongkar yang terpilih, kembalikan daftar yang dibongkar. */
    private fun open(tab: Platform, limit: Int = 2, login: Set<Platform> = emptySet()): List<Platform> {
        manager.onOpened(tab)
        alive += tab
        return manager.evictions(alive, tab, limit) { it in login }.also { alive -= it.toSet() }
    }

    @Test
    fun twoTabsStayAlive() {
        assertEquals(emptyList<Platform>(), open(TIKTOK))
        assertEquals(emptyList<Platform>(), open(YOUTUBE))
        assertEquals(emptyList<Platform>(), open(TIKTOK))
        assertEquals(setOf(TIKTOK, YOUTUBE), alive)
    }

    @Test
    fun leastRecentlyUsedTabIsEvicted() {
        open(TIKTOK)
        open(YOUTUBE)
        open(TIKTOK) // YouTube kini yang paling lama tidak dipakai.
        assertEquals(listOf(YOUTUBE), open(FACEBOOK))
        assertEquals(listOf(TIKTOK), open(INSTAGRAM))
        assertEquals(setOf(FACEBOOK, INSTAGRAM), alive)
    }

    @Test
    fun neverMoreThanTwoAcrossManySwitches() {
        repeat(5) {
            for (tab in Platform.entries) {
                open(tab)
                assert(tab in alive && alive.size <= 2)
            }
        }
    }

    @Test
    fun loginModeTabIsNeverEvicted() {
        val login = setOf(INSTAGRAM)
        open(INSTAGRAM, login = login)
        assertEquals(emptyList<Platform>(), open(TIKTOK, login = login))
        assertEquals(listOf(TIKTOK), open(YOUTUBE, login = login))
        assertEquals(listOf(YOUTUBE), open(FACEBOOK, login = login))
        assertEquals(setOf(INSTAGRAM, FACEBOOK), alive)
    }

    @Test
    fun limitMayBeExceededWhenEverythingIsProtected() {
        val login = setOf(INSTAGRAM, YOUTUBE)
        open(INSTAGRAM, login = login)
        open(YOUTUBE, login = login)
        assertEquals(emptyList<Platform>(), open(TIKTOK, login = login))
        assertEquals(3, alive.size)
        // Setelah login selesai, tab itu kembali bisa dibongkar.
        assertEquals(listOf(INSTAGRAM), open(TIKTOK, login = setOf(YOUTUBE)))
    }

    /** Hemat RAM dinyalakan saat keempat tab sudah hidup. */
    @Test
    fun loweringTheLimitEvictsOldestFirst() {
        Platform.entries.forEach { open(it, limit = 4) }
        assertEquals(Platform.entries.size, alive.size)
        assertEquals(listOf(TIKTOK, INSTAGRAM), manager.evictions(alive, FACEBOOK, 2) { false })
    }
}
