// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.data

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.drooll.R

/**
 * Konfigurasi satu platform. Urutan enum = urutan tab dari kiri ke kanan.
 *
 * [allowedPaths], [blockedPaths], dan [profilePaths] adalah sumber aturan tunggal untuk kedua lapis
 * penguncian: dipakai UrlGuard (Kotlin) dan dikirim apa adanya ke guard_core.js. Karena itu tulis
 * hanya sintaks regex yang berlaku sama di Java dan JavaScript, dalam huruf kecil (path dikecilkan
 * dulu sebelum dicocokkan).
 */
enum class Platform(
    /** Feed tanpa parameter region; untuk memuat halaman pakai [feedUrl]. */
    private val baseUrl: String,
    val loginUrl: String,
    /** Host situs, dicocokkan dengan nama persis. */
    val hosts: Set<String>,
    /** Path yang boleh dibuka saat Mode Kunci. Path lain otomatis ditolak. */
    val allowedPaths: List<String>,
    /** Selalu terlarang di luar Mode Login, juga saat Akses Profil menyala. */
    val blockedPaths: List<String>,
    /** Halaman profil dan video di dalamnya; hanya terbuka saat Akses Profil menyala. */
    val profilePaths: List<String>,
    /** Path halaman login; diblokir saat terkunci, tetapi pengguna diberi petunjuk. */
    val loginPaths: List<String>,
    /** Situs yang datanya dihapus oleh "Reset sesi". */
    val sessionSites: List<String>,
    /** Cookie yang hanya ada selama akun masuk. */
    val sessionCookie: String,
    private val regionQuery: (FeedRegion) -> String,
    val scriptFile: String,
    /** Situs tanpa tema gelap sendiri, yang digelapkan WebView saat aplikasi gelap. */
    val autoDarken: Boolean,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    /** Server tidak pernah mengirim feed kepada tamu. */
    val requiresLogin: Boolean = false,
) {
    TIKTOK(
        baseUrl = "https://www.tiktok.com/foryou",
        loginUrl = "https://www.tiktok.com/login",
        hosts = setOf("tiktok.com", "www.tiktok.com", "m.tiktok.com"),
        // Awalan opsional = kode bahasa, mis. /id-ID/foryou.
        allowedPaths = listOf("^$TIKTOK_LOCALE(/foryou)?/?$"),
        blockedPaths = listOf(
            "^$TIKTOK_LOCALE/(explore|live|tag|music|search|upload|messages|discover)(/|$)",
            "^$TIKTOK_LOCALE/@[^/]+/live(/|$)",
        ),
        profilePaths = listOf("^$TIKTOK_LOCALE/@[^/]+(/(video|photo)/[^/]+)?/?$"),
        loginPaths = listOf("^$TIKTOK_LOCALE/login(/|$)"),
        sessionSites = listOf("tiktok.com", "tiktokv.com"),
        sessionCookie = "sessionid",
        regionQuery = { "lang=" + if (it == FeedRegion.EN) "en" else it.tag },
        scriptFile = "tiktok_clean.js",
        autoDarken = true,
        label = R.string.tab_tiktok,
        icon = R.drawable.ic_tiktok,
    ),
    INSTAGRAM(
        baseUrl = "https://www.instagram.com/reels/",
        loginUrl = "https://www.instagram.com/accounts/login/?next=%2Freels%2F",
        hosts = setOf("instagram.com", "www.instagram.com"),
        allowedPaths = listOf("^/reels(/.*)?$"),
        blockedPaths = listOf(
            "^/reels/audio(/|$)", // Halaman audio, bukan feed.
            "^/(direct|explore|p|stories)(/|$)",
        ),
        // Nama akun tidak punya awalan, jadi halaman situs lain harus dikecualikan satu per satu.
        profilePaths = listOf(
            "^/(?!($INSTAGRAM_RESERVED)(/|$))[a-z0-9._]{1,30}(/reels|/reel/[^/]+)?/?$",
            "^/reel/[^/]+/?$",
        ),
        loginPaths = listOf("^/(accounts|challenge|auth_platform|consent|two_factor)(/|$)", "^/(privacy/checks|terms/unblock)(/|$)"),
        sessionSites = listOf("instagram.com"),
        sessionCookie = "sessionid",
        regionQuery = { "hl=${it.language}" },
        scriptFile = "instagram_clean.js",
        autoDarken = false,
        label = R.string.tab_instagram,
        icon = R.drawable.ic_instagram,
        requiresLogin = true,
    ),
    YOUTUBE(
        baseUrl = "https://m.youtube.com/shorts",
        loginUrl = "https://accounts.google.com/ServiceLogin?service=youtube" +
            "&continue=https%3A%2F%2Fm.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Dm%26next%3D%252Fshorts",
        hosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com"),
        allowedPaths = listOf("^/shorts(/.*)?$"),
        blockedPaths = listOf(
            "^/(watch|results|feed|playlist|hashtag|source)(/|$)",
            "^/(@[^/]+|channel/[^/]+|c/[^/]+)/search(/|$)",
        ),
        profilePaths = listOf("^/(@[^/]+|channel/[^/]+|c/[^/]+)(/.*)?$"),
        loginPaths = listOf("^/signin"),
        // Sesi YouTube berasal dari akun Google; tanpa google.com, login berikutnya langsung masuk lagi.
        sessionSites = listOf("youtube.com", "google.com"),
        sessionCookie = "LOGIN_INFO",
        regionQuery = { "hl=${it.language}&gl=${it.country}" },
        scriptFile = "youtube_clean.js",
        autoDarken = false,
        label = R.string.tab_youtube,
        icon = R.drawable.ic_youtube,
    ),
    FACEBOOK(
        baseUrl = "https://m.facebook.com/reel/",
        loginUrl = "https://m.facebook.com/login/?next=https%3A%2F%2Fm.facebook.com%2Freel%2F",
        hosts = setOf("m.facebook.com", "www.facebook.com"),
        allowedPaths = listOf("^/reels?(/.*)?$"),
        // l.facebook.com dan lm.facebook.com tertolak karena host-nya tidak terdaftar.
        blockedPaths = listOf(
            "^/reels?/create(/|$)", // Halaman unggah, bukan feed.
            "^/(home|story)\\.php",
            "^/(friends|groups|marketplace|messages|notifications|search|stories|watch|pages|menu|hashtag)(/|$)",
        ),
        profilePaths = listOf(
            "^/profile\\.php$",
            "^/people/[^/]+/[^/]+/?$",
            "^/@[a-z0-9._-]+(/reels)?/?$", // Facebook mengalihkan /nama ke /@nama.
            "^/(?!($FACEBOOK_RESERVED)(/|$))(?!.*\\.php)[a-z0-9.]+(/reels)?/?$",
        ),
        // Mencakup /login.php dan /two_step_verification.
        loginPaths = listOf("^/(login|checkpoint|recover|cookie|consent|confirmemail|privacy/consent)(\\.php)?(/|$)", "^/two_"),
        sessionSites = listOf("facebook.com"),
        sessionCookie = "c_user",
        regionQuery = { "locale=${it.language}_${it.country}" },
        scriptFile = "facebook_clean.js",
        autoDarken = true,
        label = R.string.tab_facebook,
        icon = R.drawable.ic_facebook,
    ),
    ;

    fun feedUrl(region: FeedRegion): String =
        if (region == FeedRegion.DEFAULT) baseUrl else "$baseUrl?${regionQuery(region)}"
}

private const val TIKTOK_LOCALE = "(/[a-z]{2}(-[a-z]{2,4})?)?"

/** Halaman milik situs yang bentuk path-nya sama dengan nama akun. */
private const val INSTAGRAM_RESERVED = "about|accounts|api|archive|ar|auth_platform|challenge|consent|create|data|developer|direct|" +
    "directory|download|emails|explore|graphql|legal|lite|live|locations|nametag|notifications|oauth|p|press|privacy|push|qr|" +
    "reel|reels|session|settings|stories|tags|terms|topics|tv|two_factor|web|your_activity"
private const val FACEBOOK_RESERVED = "ads|bookmarks|business|checkpoint|consent|cookie|dialog|events|friends|fundraisers|" +
    "gaming|groups|hashtag|help|home|jobs|legal|live|login|lite|marketplace|media|memories|menu|messages|messenger|notifications|" +
    "notes|pages|people|permalink|photo|photos|plugins|policies|policy|privacy|public|recover|reel|reels|saved|search|settings|" +
    "share|sharer|stories|story|terms|video|videos|watch"

/**
 * Domain yang dibuka hanya selama Mode Login, berlaku untuk semua platform karena masing-masing
 * menawarkan login lewat pihak ketiga. Begitu Mode Login dimatikan, daftar ini tidak lagi dipakai.
 */
object LoginHosts {

    /** Domain beserta semua subdomainnya. */
    private val DOMAINS = setOf(
        // Google OAuth: accounts., myaccount., consent., dan www.google.com (reCAPTCHA, 2FA).
        "google.com",
        // accounts.youtube.com (SetSID) dan m.youtube.com/signin, langkah akhir login YouTube.
        "youtube.com", "gstatic.com", "recaptcha.net",
        "facebook.com", "instagram.com", "meta.com",
        "tiktok.com", "tiktokv.com",
        "apple.com", "twitter.com", "x.com", "line.me", "kakao.com",
        "hcaptcha.com", "arkoselabs.com",
    )

    /**
     * Halaman akun Google. Google menyinkronkan sesi lewat domain negara, mis. accounts.google.co.id.
     * Saat terkunci, halaman ini diblokir dengan petunjuk Mode Login.
     */
    private val GOOGLE_ACCOUNT = Regex("^((accounts|myaccount)\\.google\\.(com?\\.)?[a-z]{2,3}|accounts\\.youtube\\.com)$")

    fun isGoogleAccount(host: String) = GOOGLE_ACCOUNT.matches(host)

    fun isAllowed(host: String) = isGoogleAccount(host) || DOMAINS.any { host == it || host.endsWith(".$it") }
}
