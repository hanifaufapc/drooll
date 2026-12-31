// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import app.drooll.data.FeedRegion
import app.drooll.data.Platform
import app.drooll.data.Platform.FACEBOOK
import app.drooll.data.Platform.INSTAGRAM
import app.drooll.data.Platform.TIKTOK
import app.drooll.data.Platform.YOUTUBE
import app.drooll.engine.Verdict.ALLOW
import app.drooll.engine.Verdict.BLOCK_EXTERNAL
import app.drooll.engine.Verdict.BLOCK_LOGIN
import app.drooll.engine.Verdict.BLOCK_ROUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlGuardTest {

    private fun expect(
        verdict: Verdict,
        platform: Platform,
        vararg urls: String,
        login: Boolean = false,
        main: Boolean = true,
        profile: Boolean = false,
    ) = urls.forEach { assertEquals("$it profil=$profile", verdict, UrlGuard.check(platform, it, main, login, profile)) }

    /** Terkunci saat Akses Profil mati, terbuka saat menyala. */
    private fun expectOnlyWithProfile(platform: Platform, vararg urls: String) {
        expect(BLOCK_ROUTE, platform, *urls, profile = false)
        expect(ALLOW, platform, *urls, profile = true)
    }

    /** Terkunci tanpa peduli Akses Profil. */
    private fun expectAlwaysBlocked(platform: Platform, vararg urls: String) {
        for (profile in listOf(false, true)) expect(BLOCK_ROUTE, platform, *urls, profile = profile)
    }

    @Test
    fun feedsAreAllowed() {
        for (region in FeedRegion.entries) for (profile in listOf(false, true)) {
            Platform.entries.forEach { expect(ALLOW, it, it.feedUrl(region), profile = profile) }
        }
        expect(
            ALLOW, TIKTOK, "https://www.tiktok.com", "https://www.tiktok.com/", "https://www.tiktok.com/foryou?lang=id",
            "https://www.tiktok.com/id-ID/foryou", "https://www.tiktok.com/en/",
        )
        expect(ALLOW, INSTAGRAM, "https://www.instagram.com/reels/DAbc_1-x/", "https://instagram.com/reels")
        expect(ALLOW, YOUTUBE, "https://m.youtube.com/shorts/tXSipr9fKdg?x=1", "https://www.youtube.com/shorts/")
        expect(ALLOW, FACEBOOK, "https://m.facebook.com/reel/#", "https://www.facebook.com/reel/123456?s=1", "https://m.facebook.com/reels/")
    }

    @Test
    fun otherPagesAreBlocked() {
        expect(
            BLOCK_ROUTE, TIKTOK, "https://www.tiktok.com/@user", "https://www.tiktok.com/%40user", "https://www.tiktok.com/explore",
            "https://www.tiktok.com/live", "https://www.tiktok.com/tag/x", "https://www.tiktok.com/music/x-1",
            "https://www.tiktok.com/search?q=/foryou", "https://www.tiktok.com/upload", "https://www.tiktok.com/id-ID/explore",
        )
        expect(
            BLOCK_ROUTE, INSTAGRAM, "https://www.instagram.com/", "https://www.instagram.com/someone/",
            "https://www.instagram.com/someone/reels/", "https://www.instagram.com/direct/inbox/",
            "https://www.instagram.com/explore/", "https://www.instagram.com/p/abc/", "https://www.instagram.com/stories/a/1/",
            "https://www.instagram.com/reels/audio/123/", "https://www.instagram.com/reelsfan/",
        )
        expect(
            BLOCK_ROUTE, YOUTUBE, "https://m.youtube.com/", "https://m.youtube.com/@user/shorts", "https://m.youtube.com/channel/UC1",
            "https://m.youtube.com/c/x", "https://m.youtube.com/watch?v=1", "https://m.youtube.com/results?search_query=a",
            "https://m.youtube.com/feed/library", "https://m.youtube.com/source/abc/shorts",
        )
        expect(
            BLOCK_ROUTE, FACEBOOK, "https://m.facebook.com/", "https://m.facebook.com/someone", "https://m.facebook.com/someone/reels/",
            "https://m.facebook.com/profile.php?id=1", "https://m.facebook.com/watch/", "https://m.facebook.com/groups/1",
            "https://m.facebook.com/reel/create/", "https://m.facebook.com/hashtag/x", "https://l.facebook.com/l.php?u=x",
        )
    }

    @Test
    fun facebookOnlyOpensReels() {
        val hosts = listOf("https://m.facebook.com", "https://www.facebook.com")
        for (host in hosts) {
            for (path in listOf("/reel", "/reel/", "/reel/123456", "/reel/123456/?s=1", "/reels", "/reels/", "/reels/123")) {
                expect(ALLOW, FACEBOOK, host + path)
            }
            for (path in listOf(
                "", "/", "/nama.akun", "/nama.akun/reels/", "/profile.php?id=1", "/home.php", "/friends", "/friends/center/requests",
                "/groups/1", "/marketplace", "/marketplace/item/1", "/messages/t/1", "/notifications", "/search/top?q=reel",
                "/story.php?story_fbid=1", "/stories/1", "/watch/?v=1", "/pages/x/1", "/menu", "/menu/bookmarks", "/hashtag/x",
                "/reel/create/", "/reels/create", "/reelsfan", "/share/r/abc",
            )) {
                expect(BLOCK_ROUTE, FACEBOOK, host + path)
            }
        }
        expect(
            BLOCK_ROUTE, FACEBOOK, "https://l.facebook.com/l.php?u=https%3A%2F%2Fm.facebook.com%2Freel%2F",
            "https://lm.facebook.com/l.php?u=x", "https://l.facebook.com/reel/", "https://messenger.com/", "https://www.messenger.com/t/1",
            "https://m.me/x", "https://m.facebook.com.evil.com/reel/", "https://m.facebook.com@evil.com/reel/",
        )
    }

    @Test
    fun facebookAppSchemesAreAlwaysBlocked() {
        for (login in listOf(false, true)) for (main in listOf(false, true)) {
            expect(
                BLOCK_EXTERNAL, FACEBOOK, "fb://reel/1", "FB://profile/1", "fblite://x", "fb-messenger://user/1", "fb-service://x",
                "messenger://t/1", "intent://reel/1#Intent;package=com.facebook.katana;end", "market://details?id=com.facebook.lite",
                "https://play.google.com/store/apps/details?id=com.facebook.katana", login = login, main = main,
            )
        }
    }

    @Test
    fun facebookLoginOnlyOpensInLoginMode() {
        for (host in listOf("https://m.facebook.com", "https://www.facebook.com")) {
            for (path in listOf(
                "/login", "/login/", "/login.php?next=x", "/login/device-based/regular/login/", "/login/save-device/", "/checkpoint/1/",
                "/two_step_verification/two_factor/?flow=x", "/recover/initiate/", "/cookie/consent/", "/consent/user_cookie_choice/",
            )) {
                expect(BLOCK_LOGIN, FACEBOOK, host + path)
                expect(ALLOW, FACEBOOK, host + path, login = true)
            }
        }
        expect(BLOCK_ROUTE, FACEBOOK, "https://facebook.com.evil.com/login", "https://evil.com/login", login = true)
    }

    /** Media dimuat sebagai subresource (tidak melewati UrlGuard) atau iframe, jadi tidak boleh tertahan. */
    @Test
    fun facebookCdnIsNotBlocked() {
        expect(ALLOW, FACEBOOK, "https://video.xx.fbcdn.net/v/1.mp4", "https://static.xx.fbcdn.net/x", "https://lookaside.fbsbx.com/x", main = false)
    }

    @Test
    fun externalAppsAreAlwaysBlocked() {
        for (login in listOf(false, true)) for (main in listOf(false, true)) {
            expect(
                BLOCK_EXTERNAL, TIKTOK, "intent://x#Intent;scheme=snssdk1233;end", "INTENT://x", "snssdk1233://aweme", "fb://reel/1",
                "tiktok://feed", "instagram://user", "vnd.youtube://abc", "market://details?id=a", "tel:123", "mailto:a@b.c",
                "https://play.google.com/store/apps/details?id=a", login = login, main = main,
            )
        }
    }

    @Test
    fun hostCannotBeSpoofed() {
        expect(
            BLOCK_ROUTE, TIKTOK, "https://evil.com/foryou", "https://www.tiktok.com.evil.com/foryou",
            "https://www.tiktok.com@evil.com/foryou", "https://evil.com\\@www.tiktok.com/foryou", "https://eviltiktok.com/foryou",
        )
        expect(BLOCK_ROUTE, TIKTOK, "https://evil-google.com/", "https://accounts.google.evil.com/", login = true)
    }

    @Test
    fun loginPagesNeedLoginMode() {
        val google = "https://accounts.google.com/ServiceLogin"
        expect(BLOCK_LOGIN, TIKTOK, "https://www.tiktok.com/login/phone")
        expect(BLOCK_LOGIN, INSTAGRAM, INSTAGRAM.loginUrl, "https://www.instagram.com/challenge/1/")
        expect(BLOCK_LOGIN, FACEBOOK, FACEBOOK.loginUrl, "https://m.facebook.com/checkpoint/1/")
        expect(BLOCK_LOGIN, YOUTUBE, google, YOUTUBE.loginUrl)
        Platform.entries.forEach {
            expect(
                ALLOW, it, it.loginUrl, google, "https://accounts.google.co.id/accounts/SetSID", "https://m.facebook.com/login",
                "https://appleid.apple.com/auth/authorize", login = true,
            )
        }
    }

    /** Setiap langkah login YouTube: terbuka di Mode Login, terkunci lagi begitu mode itu dimatikan. */
    @Test
    fun googleOAuthFlowOnlyOpensInLoginMode() {
        val accountPages = arrayOf(
            YOUTUBE.loginUrl,
            "https://accounts.google.com/v3/signin/identifier?continue=https%3A%2F%2Fm.youtube.com%2Fsignin",
            "https://accounts.google.com/v3/signin/challenge/pwd?TL=x",
            "https://accounts.google.com/o/oauth2/v2/auth?client_id=x&redirect_uri=https%3A%2F%2Fm.youtube.com",
            "https://accounts.google.com/CheckCookie?continue=x",
            "https://accounts.google.co.id/accounts/SetSID?ssdc=1",
            "https://accounts.youtube.com/accounts/SetSID?ssdc=1",
            "https://myaccount.google.com/signinoptions/two-step-verification",
        )
        val redirects = arrayOf(
            "https://m.youtube.com/signin?action_handle_signin=true&app=m&next=%2Fshorts",
            "https://consent.youtube.com/m?continue=x", "https://consent.google.com/ml?continue=x",
            "https://www.google.com/recaptcha/api2/demo",
        )
        expect(ALLOW, YOUTUBE, *accountPages, *redirects, login = true)
        expect(BLOCK_LOGIN, YOUTUBE, *accountPages, redirects[0])
        expect(BLOCK_ROUTE, YOUTUBE, *redirects.drop(1).toTypedArray())
    }

    @Test
    fun loginModeDoesNotOpenLookalikeOrUnrelatedHosts() {
        expect(
            BLOCK_ROUTE, YOUTUBE, "https://accounts.google.com.evil.com/", "https://accounts.google.com@evil.com/",
            "https://accounts-google.com/", "https://accounts.youtube.com.evil.net/", "https://myaccount.google.evil.com/",
            "https://example.com/", login = true,
        )
    }

    @Test
    fun subframesMayLoadWebContent() {
        expect(ALLOW, TIKTOK, "https://www.google.com/recaptcha/api2/anchor", "about:srcdoc", main = false)
    }

    @Test
    fun tiktokProfileAccess() {
        val site = "https://www.tiktok.com"
        expectOnlyWithProfile(
            TIKTOK, "$site/@user", "$site/@User.Name_1/", "$site/%40user", "$site/@user/video/7300000000000000000?lang=en",
            "$site/@user/photo/73", "$site/id-ID/@user", "https://m.tiktok.com/@user",
        )
        expectAlwaysBlocked(
            TIKTOK, "$site/explore", "$site/live", "$site/@user/live", "$site/search?q=@user", "$site/search/user?q=a", "$site/tag/x",
            "$site/music/x-1", "$site/messages", "$site/upload", "$site/id-ID/explore", "$site/@user/playlist/a-1",
            "https://evil.com/@user", "https://www.tiktok.com.evil.com/@user",
        )
    }

    @Test
    fun instagramProfileAccess() {
        val site = "https://www.instagram.com"
        expectOnlyWithProfile(
            INSTAGRAM, "$site/some.one_1", "$site/some.one_1/", "$site/SomeOne/", "$site/someone/reels/", "$site/someone/reel/DAbc_1-x/",
            "$site/reel/DAbc_1-x/", "$site/explorer.id/", "$site/direct.akun/",
        )
        expectAlwaysBlocked(
            INSTAGRAM, "$site/", "$site/direct/inbox/", "$site/direct", "$site/DIRECT/inbox/", "$site/explore/", "$site/explore/tags/x/",
            "$site/stories/someone/1/", "$site/p/DAbc/", "$site/reels/audio/1/", "$site/web/", "$site/settings/", "$site/someone/tagged/",
            "$site/notifications/", "https://evil.com/someone/",
        )
    }

    @Test
    fun youtubeProfileAccess() {
        val site = "https://m.youtube.com"
        expectOnlyWithProfile(
            YOUTUBE, "$site/@user", "$site/@user/shorts", "$site/@user/featured?x=1", "$site/%40user/shorts", "$site/channel/UC1_-x",
            "$site/channel/UC1/shorts", "$site/c/nama", "$site/c/nama/shorts", "https://www.youtube.com/@user",
        )
        expectAlwaysBlocked(
            YOUTUBE, "$site/", "$site/watch?v=1", "$site/results?search_query=a", "$site/feed/subscriptions", "$site/feed/library",
            "$site/playlist?list=1", "$site/hashtag/x", "$site/source/a/shorts", "$site/@user/search?query=a", "https://evil.com/@user",
        )
    }

    @Test
    fun facebookProfileAccess() {
        for (site in listOf("https://m.facebook.com", "https://www.facebook.com")) {
            expectOnlyWithProfile(
                FACEBOOK, "$site/profile.php?id=1", "$site/nama.akun", "$site/nama.akun/", "$site/nama.akun/reels/",
                "$site/people/Nama/1000/", "$site/friendship.id",
                "$site/@NASA/?hr=1&_rdr", "$site/@nama.akun/reels/",
            )
            expectAlwaysBlocked(
                FACEBOOK, "$site/", "$site/home.php", "$site/marketplace", "$site/marketplace/item/1", "$site/groups/1", "$site/groups",
                "$site/messages/t/1", "$site/friends", "$site/friends/requests", "$site/watch/?v=1", "$site/search/top?q=a",
                "$site/notifications", "$site/story.php?id=1", "$site/stories/1", "$site/permalink.php?id=1", "$site/reel/create/",
                "$site/events/", "$site/gaming/", "$site/menu", "$site/@NASA/marketplace/",
            )
        }
        expectAlwaysBlocked(FACEBOOK, "https://l.facebook.com/l.php?u=x", "https://l.facebook.com/nama.akun", "https://lm.facebook.com/x")
    }

    @Test
    fun profileAccessNeverOpensExternalApps() {
        for (platform in Platform.entries) for (main in listOf(false, true)) {
            expect(
                BLOCK_EXTERNAL, platform, "intent://@user#Intent;scheme=snssdk1233;end", "snssdk1180://user/profile/1", "tiktok://user",
                "instagram://user?username=a", "fb://profile/1", "vnd.youtube://channel/UC1", "market://details?id=a",
                "https://play.google.com/store/apps/details?id=a", main = main, profile = true,
            )
        }
    }

    @Test
    fun profileAccessDoesNotUnlockLoginPages() {
        for (platform in Platform.entries) expect(BLOCK_LOGIN, platform, platform.loginUrl, profile = true)
    }

    /** Izin satu platform tidak berlaku untuk situs platform lain. */
    @Test
    fun profileAccessStaysOnItsOwnSite() {
        expectAlwaysBlocked(TIKTOK, "https://www.instagram.com/someone/", "https://m.youtube.com/@user")
        expectAlwaysBlocked(YOUTUBE, "https://www.tiktok.com/@user")
    }

    @Test
    fun feedIsToldApartFromProfiles() {
        for (region in FeedRegion.entries) Platform.entries.forEach { assertTrue(UrlGuard.isFeed(it, it.feedUrl(region))) }
        assertTrue(UrlGuard.isFeed(YOUTUBE, "https://m.youtube.com/shorts/abc"))
        assertFalse(UrlGuard.isFeed(TIKTOK, "https://www.tiktok.com/@user/video/1"))
        assertFalse(UrlGuard.isFeed(INSTAGRAM, "https://www.instagram.com/someone/reels/"))
        assertFalse(UrlGuard.isFeed(YOUTUBE, "https://m.youtube.com/@user/shorts"))
        assertFalse(UrlGuard.isFeed(FACEBOOK, "https://m.facebook.com/profile.php?id=1"))
        assertFalse(UrlGuard.isFeed(TIKTOK, "about:blank"))
    }

    @Test
    fun samePageIgnoresAliases() {
        val nasa = "https://m.facebook.com/NASA/#"
        for (alias in listOf("https://m.facebook.com/@NASA/?hr=1&_rdr", "https://m.facebook.com/NASA/", "https://m.facebook.com/nasa")) {
            assertTrue(alias, UrlGuard.isSamePage(nasa, alias))
        }
        assertFalse(UrlGuard.isSamePage(nasa, "https://m.facebook.com/reel/#"))
        assertFalse(UrlGuard.isSamePage("https://m.facebook.com/profile.php?id=1", "https://m.facebook.com/profile.php?id=2"))
        assertFalse(UrlGuard.isSamePage("https://m.youtube.com/shorts/a", "https://m.youtube.com/shorts/b"))
        assertFalse(UrlGuard.isSamePage("https://m.youtube.com/@user/shorts", "https://m.youtube.com/@user"))
    }

    /** Kasus alamat untuk canonicalPath, yang juga ada di guard_core.js. */
    @Test
    fun sharedCasesMatch() {
        val lines = checkNotNull(javaClass.getResource("/url_cases.tsv")).readText().lines()
        val cases = lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
        assertTrue(cases.size > 60)
        for ((verdict, platform, profile, url) in cases) {
            expect(Verdict.valueOf(verdict), Platform.valueOf(platform), url, profile = profile == "1")
        }
    }

    @Test
    fun dangerousSchemesNeverReplaceThePage() {
        val pages = arrayOf(
            "javascript:alert(1)", "JAVASCRIPT:alert(1)", " JaVaScRiPt:alert(1)", "data:text/html,x", "DATA:text/html;base64,eA==",
            "blob:https://www.tiktok.com/1", "about:srcdoc", "about:config", "https:evil.com", "https:/evil.com", "http://", "https:///foryou",
        )
        val apps = arrayOf(
            "file:///etc/hosts", "FILE:///data/data/app.drooll/app_webview/Default/Cookies", "content://settings/secure",
            "android-app://com.example", "chrome://settings", "ftp://a/b", "java\nscript:alert(1)", "foryou", "",
        )
        for (login in listOf(false, true)) for (platform in Platform.entries) {
            expect(BLOCK_ROUTE, platform, *pages, login = login, profile = true)
            expect(BLOCK_EXTERNAL, platform, *apps, login = login, profile = true)
            expect(ALLOW, platform, "about:blank", "about:blank#blocked", login = login)
        }
    }

    @Test
    fun embeddedFramesMayUseLocalContentButNotFilesOrScripts() {
        expect(ALLOW, TIKTOK, "about:blank", "about:srcdoc", "blob:https://www.tiktok.com/1", "data:text/html,x", main = false)
        expect(BLOCK_ROUTE, TIKTOK, "javascript:alert(1)", main = false)
        expect(BLOCK_EXTERNAL, TIKTOK, "file:///etc/hosts", "content://x", main = false)
    }

    @Test
    fun loginModeRejectsDisguisedHosts() {
        expect(
            BLOCK_ROUTE, YOUTUBE, "https://accounts.google.com:x@evil.com/", "https://user@accounts.google.com/",
            "https://accounts.google.com:8443/", "https://evil.com\\@accounts.google.com/", "https://evil.com/?https://accounts.google.com/",
            login = true,
        )
    }

    /** Setiap langkah pengalihan dinilai sendiri; situs tepercaya tidak bisa menjadi batu loncatan. */
    @Test
    fun everyHopOfARedirectChainIsChecked() {
        val hops = listOf(
            "https://m.youtube.com/shorts" to ALLOW,
            "https://m.youtube.com/redirect?q=https%3A%2F%2Fevil.com" to BLOCK_ROUTE,
            "https://www.google.com/url?q=https://m.youtube.com/shorts" to BLOCK_ROUTE,
            "https://evil.com/shorts" to BLOCK_ROUTE,
            "intent://evil.com#Intent;end" to BLOCK_EXTERNAL,
        )
        for ((url, verdict) in hops) expect(verdict, YOUTUBE, url, profile = true)
    }

    /** Potongan alamat jahat dirangkai acak: tidak satu pun boleh lolos ke luar feed. */
    @Test
    fun randomAddressesNeverEscapeTheFeed() {
        val random = kotlin.random.Random(20261231)
        val parts = listOf(
            "https://", "HTTP://", "www.tiktok.com", "m.youtube.com", "evil.com", "@", ":", "\\", "/", "//", "..", ".", "%2e", "%2f", "%5C",
            "%252e", "%00", "\t", "#", "?", "foryou", "shorts", "reel", "reels", "watch", "explore", "direct", "javascript:", "data:", "intent://",
        )
        repeat(200_000) {
            val url = (if (random.nextInt(4) > 0) "https://" else "") + List(random.nextInt(1, 9)) { parts.random(random) }.joinToString("")
            val platform = Platform.entries.random(random)
            if (UrlGuard.check(platform, url, isMainFrame = true, loginMode = false, allowProfile = false) != ALLOW) return@repeat
            // Dinilai ulang dengan pengurai milik Java, yang tidak berbagi kode dengan UrlGuard.
            val parsed = java.net.URI(url.trim().replace('\\', '/').substringBefore('#').substringBefore('?'))
            assertTrue(url, parsed.host?.lowercase() in platform.hosts && parsed.userInfo == null)
            var decoded = parsed.rawPath.orEmpty()
            repeat(5) { decoded = java.net.URLDecoder.decode(decoded, "UTF-8") }
            val path = java.nio.file.Paths.get("/$decoded").normalize().toString().lowercase()
            assertTrue("$url -> $path", path == "/" && platform == TIKTOK || listOf("/foryou", "/shorts", "/reel", "/reels").any { path == it || path.startsWith("$it/") })
        }
    }

    @Test
    fun siteCheckIsNotFooledByUserinfo() {
        assertTrue(UrlGuard.isOnSite(TIKTOK, "https://www.tiktok.com/foryou"))
        for (url in listOf("https://www.tiktok.com:x@evil.com/foryou", "https://www.tiktok.com@evil.com/", "https://evil.com\\@www.tiktok.com/")) {
            assertFalse(url, UrlGuard.isOnSite(TIKTOK, url))
        }
    }
}
