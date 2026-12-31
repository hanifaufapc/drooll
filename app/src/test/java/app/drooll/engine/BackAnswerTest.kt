// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackAnswerTest {

    @Test
    fun `titik di dalam halaman dibaca`() {
        assertEquals(0.5f to 0.25f, BackAnswer.pointOf("[0.5,0.25]"))
        assertEquals(0f to 1f, BackAnswer.pointOf(" [0, 1] "))
    }

    @Test
    fun `jawaban lain bukan titik`() {
        for (answer in listOf(null, "null", "true", "false", "[]", "[0.5]", "[0.5,0.5,0.5]", "[2,0.5]", "[-1,0]", "[\"a\",0]", "[NaN,0]")) {
            assertNull(answer, BackAnswer.pointOf(answer))
        }
    }
}
