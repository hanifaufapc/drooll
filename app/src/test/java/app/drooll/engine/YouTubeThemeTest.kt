// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeThemeTest {

    private fun pref(cookies: String?, dark: Boolean) =
        YouTubeTheme.cookieFor(cookies, dark)?.substringBefore(";")

    @Test
    fun `gelap menambah penanda dan terang mencabutnya`() {
        assertEquals("PREF=tz=Asia.Jakarta&f6=40000000", pref("A=1; PREF=tz=Asia.Jakarta; B=2", dark = true))
        assertEquals("PREF=tz=Asia.Jakarta", pref("PREF=f6=40000000&tz=Asia.Jakarta", dark = false))
        assertEquals("PREF=f6=40000000", pref(null, dark = true))
    }

    @Test
    fun `cookie yang sudah sesuai tidak ditulis ulang`() {
        assertNull(pref("PREF=f6=40000000&tz=Asia.Jakarta", dark = true))
        assertNull(pref("PREF=tz=Asia.Jakarta", dark = false))
        assertNull(pref(null, dark = false))
    }

    @Test
    fun `pilihan pengguna di bit lain tetap utuh`() {
        assertEquals("PREF=hl=id&f6=400", pref("PREF=f6=40000400&hl=id", dark = false))
        assertEquals("PREF=hl=id&f6=40080000", pref("PREF=f6=80000&hl=id", dark = true))
        assertNull(pref("PREF=f6=rusak", dark = true))
    }
}
