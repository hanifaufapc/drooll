// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import app.drooll.data.Platform
import java.util.Locale

/** Menghapus cookie, cache, dan penyimpanan web, sehingga situs kembali ke keadaan belum login. */
object SessionCleaner {

    /** @param onDone dipanggil di main thread setelah semua data terhapus. */
    @SuppressLint("RequiresFeature") // Sudah diperiksa di awal; lint tidak mengenali return lebih awal.
    fun clear(context: Context, platform: Platform, onDone: () -> Unit = {}) {
        if (Platform.YOUTUBE == platform) expireCookies(regionalGoogleHosts(), emptyList())
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            clearManually(platform)
            clearHttpCache(context)
            CookieManager.getInstance().flush()
            onDone()
            return
        }
        var remaining = platform.sessionSites.size
        for (site in platform.sessionSites) {
            WebStorageCompat.deleteBrowsingDataForSite(WebStorage.getInstance(), site) {
                if (--remaining == 0) {
                    CookieManager.getInstance().flush()
                    onDone()
                }
            }
        }
    }

    /** Termasuk cookie penyedia login pihak ketiga (Apple, X, dan lainnya). */
    fun clearAll(context: Context, onDone: () -> Unit = {}) {
        val storage = WebStorage.getInstance()
        storage.deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                WebStorageCompat.deleteBrowsingData(storage, onDone)
            } else {
                clearHttpCache(context)
                onDone()
            }
        }
    }

    /** WebView lama: tidak ada API per situs, jadi cookie dikedaluwarsakan satu per satu. */
    private fun clearManually(platform: Platform) {
        val hosts = platform.hosts + platform.sessionSites.flatMap { listOf(it, "www.$it", "accounts.$it") }
        expireCookies(hosts, platform.sessionSites)
        hosts.forEach { WebStorage.getInstance().deleteOrigin("https://$it") }
    }

    /** @param sites domain induk yang cookie-nya juga berlaku untuk [hosts]. */
    private fun expireCookies(hosts: Collection<String>, sites: List<String>) {
        val cookies = CookieManager.getInstance()
        for (host in hosts) {
            val url = "https://$host"
            val names = cookies.getCookie(url).orEmpty().split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }
            val domains = sites.filter { host == it || host.endsWith(".$it") } + host.removePrefix("accounts.")
            for (name in names) {
                val expired = "$name=; Max-Age=0; Path=/; Secure"
                cookies.setCookie(url, expired)
                domains.distinct().forEach { cookies.setCookie(url, "$expired; Domain=.$it") }
            }
        }
    }

    /**
     * Google menyalin sesi ke domain negara (mis. accounts.google.co.id) saat login YouTube. Domain itu
     * tergantung alamat IP pengguna, jadi semua negara diperiksa; yang tanpa cookie dilewati.
     */
    private fun regionalGoogleHosts() = Locale.getISOCountries().map { it.lowercase() }.flatMap { country ->
        listOf("google.$country", "google.co.$country", "google.com.$country").map { "accounts.$it" }
    }

    /** Cache HTTP dipakai bersama semua WebView, dan hanya bisa dihapus lewat sebuah instance. */
    private fun clearHttpCache(context: Context) = WebView(context.applicationContext).run {
        clearCache(true)
        destroy()
    }
}
