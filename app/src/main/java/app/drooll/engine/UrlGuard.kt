// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import app.drooll.data.LoginHosts
import app.drooll.data.Platform

enum class Verdict {
    ALLOW,

    /** Scheme aplikasi eksternal atau Play Store. */
    BLOCK_EXTERNAL,

    /** Halaman web di luar feed. */
    BLOCK_ROUTE,

    /** Situs meminta login padahal tab sedang terkunci. */
    BLOCK_LOGIN,
}

/**
 * Lapis 1: keputusan navigasi. Hanya menilai navigasi dokumen; request CDN, API, dan media
 * tidak melewati kelas ini sehingga tidak pernah terblokir.
 */
object UrlGuard {

    // Tanpa android.net.Uri supaya bisa diuji sebagai unit test JVM biasa.
    private val HTTP_URL = Regex("^(https?)://([^/?#]*)([^?#]*)", RegexOption.IGNORE_CASE)

    /** Skema tanpa alamat situs. Wajar di dalam iframe (CAPTCHA), tidak pernah sebagai halaman utama. */
    private val FRAME_SCHEMES = setOf("about", "blob", "data")

    private val ENCODED_ASCII = Regex("%([0-7][0-9a-fA-F])")
    private val ENCODED_SLASH = Regex("%(2f|5c)", RegexOption.IGNORE_CASE)
    private const val MAX_DECODE_ROUNDS = 3

    /**
     * @property host huruf kecil, tanpa userinfo dan port.
     * @property path hasil [canonicalPath], atau null bila bentuknya mencurigakan.
     * @property isPlain tanpa userinfo dan port tidak lazim. Situs resmi tidak pernah memakainya; keduanya
     *   hanya berguna untuk menyamarkan tujuan sebenarnya.
     */
    private class Address(val host: String, val path: String?, val isPlain: Boolean)

    private fun parse(url: String): Address? {
        // Browser memperlakukan "\\" sebagai "/", jadi https://evil.com\@situs.com menuju evil.com.
        val (scheme, authority, path) = HTTP_URL.find(url.trim().replace('\\', '/'))?.destructured ?: return null
        val host = authority.substringAfterLast('@').substringBefore(':').lowercase()
        val defaultPort = if (scheme.equals("https", ignoreCase = true)) 443 else 80
        val isPlain = authority.lowercase().let { it == host || it == "$host:$defaultPort" }
        return Address(host, canonicalPath(path), isPlain)
    }

    /**
     * Path sebagaimana dibaca server: huruf kecil, tanpa penyandian, "." dan "..", atau "//". Tanpa ini
     * /shorts/%2e%2e/watch lolos sebagai Shorts. Null bila memuat garis miring tersandi, karakter kendali,
     * atau penyandian berlapis, yang tidak pernah ada di alamat situs yang wajar.
     *
     * Padanannya di JavaScript ada di guard_core.js; keduanya diuji dengan url_cases.tsv yang sama.
     */
    private fun canonicalPath(raw: String): String? {
        var path = raw
        var rounds = 0
        while (true) {
            if (ENCODED_SLASH.containsMatchIn(path)) return null
            val decoded = ENCODED_ASCII.replace(path) { it.groupValues[1].toInt(16).toChar().toString() }
            if (decoded == path) break
            if (++rounds > MAX_DECODE_ROUNDS) return null
            path = decoded
        }
        if (path.any { it < ' ' || it == '\u007F' }) return null

        val segments = mutableListOf<String>()
        for (segment in path.split('/')) when (segment) {
            "", "." -> Unit
            ".." -> segments.removeLastOrNull()
            else -> segments += segment
        }
        val end = if (segments.isNotEmpty() && path.endsWith('/')) "/" else ""
        return (segments.joinToString("/", prefix = "/") + end).lowercase()
    }

    private class Rules(platform: Platform) {
        val allowed = platform.allowedPaths.map(::Regex)
        val blocked = platform.blockedPaths.map(::Regex)
        val login = platform.loginPaths.map(::Regex)
        val profile = platform.profilePaths.map(::Regex)
    }

    private val rules = Platform.entries.associateWith(::Rules)

    /** @param allowProfile hanya menambah [Platform.profilePaths]; aplikasi eksternal tetap diblokir. */
    fun check(
        platform: Platform,
        url: String,
        isMainFrame: Boolean,
        loginMode: Boolean,
        allowProfile: Boolean = false,
    ): Verdict {
        val address = parse(url) ?: return checkWithoutAddress(url, isMainFrame)
        val host = address.host

        if (host.trimEnd('.').let { it == "play.google.com" || it == "market.android.com" }) return Verdict.BLOCK_EXTERNAL

        // iframe (CAPTCHA, widget login) tidak mengubah halaman yang dilihat pengguna.
        if (!isMainFrame) return Verdict.ALLOW
        if (!address.isPlain) return Verdict.BLOCK_ROUTE

        if (loginMode) return if (LoginHosts.isAllowed(host)) Verdict.ALLOW else Verdict.BLOCK_ROUTE

        val rule = rules.getValue(platform)
        if (host !in platform.hosts) {
            return if (LoginHosts.isGoogleAccount(host)) Verdict.BLOCK_LOGIN else Verdict.BLOCK_ROUTE
        }
        val path = address.path ?: return Verdict.BLOCK_ROUTE
        return when {
            rule.login.any { it.containsMatchIn(path) } -> Verdict.BLOCK_LOGIN
            rule.blocked.any { it.containsMatchIn(path) } -> Verdict.BLOCK_ROUTE
            rule.allowed.any { it.containsMatchIn(path) } -> Verdict.ALLOW
            allowProfile && rule.profile.any { it.containsMatchIn(path) } -> Verdict.ALLOW
            else -> Verdict.BLOCK_ROUTE
        }
    }

    /** Alamat tanpa "http(s)://host": skema lain, atau http yang rusak. */
    private fun checkWithoutAddress(url: String, isMainFrame: Boolean): Verdict {
        val scheme = url.substringBefore(':', "").trim().lowercase()
        return when {
            scheme == "http" || scheme == "https" || scheme == "javascript" -> Verdict.BLOCK_ROUTE
            scheme !in FRAME_SCHEMES -> Verdict.BLOCK_EXTERNAL
            // Halaman kosong dipakai aplikasi ini sendiri dan oleh popup OAuth yang baru dibuka.
            !isMainFrame || url.trim().substringBefore('#').equals("about:blank", ignoreCase = true) -> Verdict.ALLOW
            else -> Verdict.BLOCK_ROUTE
        }
    }

    /** Apakah [url] berada di situs [platform] sendiri, bukan di penyedia login pihak ketiga. */
    fun isOnSite(platform: Platform, url: String): Boolean =
        parse(url)?.let { it.isPlain && it.host in platform.hosts } == true

    /** Path [url] dalam bentuk baku, atau null bila bukan alamat web yang wajar. */
    fun pathOf(url: String): String? = parse(url)?.path

    /** Apakah [url] halaman feed utama, bukan halaman profil atau halaman kosong. */
    fun isFeed(platform: Platform, url: String): Boolean =
        url.startsWith("http", ignoreCase = true) &&
            check(platform, url, isMainFrame = true, loginMode = false) == Verdict.ALLOW

    /**
     * Apakah dua alamat menampilkan halaman yang sama. Facebook mengisi riwayat dengan /@Nama/, /Nama/,
     * dan /Nama/# untuk satu profil, sehingga tombol Back tampak tidak berfungsi.
     */
    fun isSamePage(first: String, second: String): Boolean = pageKey(first) == pageKey(second)

    private fun pageKey(url: String): String {
        val path = pathOf(url)?.trimEnd('/')?.replace("/@", "/") ?: return url
        // Di profile.php, identitas akunnya ada di parameter.
        val query = if (path.endsWith(".php")) url.substringAfter('?', "").substringBefore('#') else ""
        return "$path?$query"
    }
}
