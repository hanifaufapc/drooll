// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

/** Arti kegagalan memuat halaman utama bagi pengguna. */
enum class LoadError {
    OFFLINE,
    FAILED,

    /** Bukan gangguan: navigasi yang kita batalkan sendiri. */
    IGNORED,
    ;

    companion object {
        private val CANCELLED = Regex("ERR_(ABORTED|BLOCKED_BY_\\w+)")
        private val NO_NETWORK = Regex("ERR_(INTERNET_DISCONNECTED|NAME_NOT_RESOLVED|ADDRESS_UNREACHABLE|NETWORK_\\w+|PROXY_\\w+|DNS_\\w+)")

        /** @param description teks galat Chromium, mis. "net::ERR_INTERNET_DISCONNECTED". */
        fun of(description: String): LoadError = when {
            CANCELLED.containsMatchIn(description) -> IGNORED
            NO_NETWORK.containsMatchIn(description) -> OFFLINE
            else -> FAILED
        }
    }
}
