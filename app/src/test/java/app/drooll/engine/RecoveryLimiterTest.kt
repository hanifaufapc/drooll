// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryLimiterTest {

    private var now = 0L
    private val limiter = RecoveryLimiter { now }

    @Test
    fun `menyerah setelah batas tercapai lalu pulih seiring waktu`() {
        repeat(RecoveryLimiter.MAX_RECOVERIES) {
            assertTrue(limiter.tryRecover())
            now += 1_000
        }
        assertFalse(limiter.tryRecover())
        now = RecoveryLimiter.WINDOW_MS - 1
        assertFalse(limiter.tryRecover())
        now = RecoveryLimiter.WINDOW_MS // Hanya pemulihan pertama yang kedaluwarsa.
        assertTrue(limiter.tryRecover())
        assertFalse(limiter.tryRecover())
    }

    @Test
    fun `pelanggaran yang jarang selalu dipulihkan`() {
        repeat(50) {
            assertTrue(limiter.tryRecover())
            now += RecoveryLimiter.WINDOW_MS / 2
        }
    }
}
