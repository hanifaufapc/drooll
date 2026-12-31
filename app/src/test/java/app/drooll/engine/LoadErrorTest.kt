// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class LoadErrorTest {

    private fun expect(kind: LoadError, vararg descriptions: String) =
        descriptions.forEach { assertEquals(it, kind, LoadError.of(it)) }

    @Test
    fun missingNetworkIsOffline() =
        expect(LoadError.OFFLINE, "net::ERR_INTERNET_DISCONNECTED", "net::ERR_NAME_NOT_RESOLVED", "net::ERR_NETWORK_CHANGED")

    @Test
    fun otherProblemsAreFailures() =
        expect(LoadError.FAILED, "net::ERR_CONNECTION_REFUSED", "net::ERR_TIMED_OUT", "net::ERR_EMPTY_RESPONSE", "")

    /** Navigasi yang dibatalkan UrlGuard tidak boleh memunculkan pesan galat. */
    @Test
    fun cancelledNavigationIsIgnored() =
        expect(LoadError.IGNORED, "net::ERR_ABORTED", "net::ERR_BLOCKED_BY_CLIENT", "net::ERR_BLOCKED_BY_RESPONSE")
}
