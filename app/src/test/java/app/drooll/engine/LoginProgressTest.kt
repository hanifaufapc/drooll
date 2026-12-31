// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import app.drooll.data.Platform
import org.junit.Assert.assertEquals
import org.junit.Test

class LoginProgressTest {

    private fun check(expected: LoginProgress, platform: Platform, url: String, cookies: String?) =
        assertEquals("$platform $url", expected, LoginProgress.of(platform, url, cookies))

    @Test
    fun `selesai begitu sesi ada dan halaman login terlewati`() {
        check(LoginProgress.LOGGED_IN, Platform.TIKTOK, "https://www.tiktok.com/foryou", "ttwid=1; sessionid=abc")
        check(LoginProgress.LOGGED_IN, Platform.INSTAGRAM, "https://www.instagram.com/", "csrftoken=x; sessionid=1%3Aabc")
        check(LoginProgress.LOGGED_IN, Platform.YOUTUBE, "https://m.youtube.com/shorts/abc", "PREF=a; LOGIN_INFO=AFm:x=")
        check(LoginProgress.LOGGED_IN, Platform.FACEBOOK, "https://m.facebook.com/", "datr=1; c_user=100")
    }

    @Test
    fun `halaman login lanjutan tetap ditunggu walau sesi sudah ada`() {
        check(LoginProgress.PENDING, Platform.INSTAGRAM, "https://www.instagram.com/accounts/onetap/?next=%2F", "sessionid=a")
        check(LoginProgress.PENDING, Platform.INSTAGRAM, "https://www.instagram.com/challenge/x/", "sessionid=a")
        check(LoginProgress.PENDING, Platform.FACEBOOK, "https://m.facebook.com/login/save-device/", "c_user=1")
        check(LoginProgress.PENDING, Platform.FACEBOOK, "https://m.facebook.com/checkpoint/1/", "c_user=1")
        check(LoginProgress.PENDING, Platform.TIKTOK, "https://www.tiktok.com/login/phone-or-email", "sessionid=a")
        check(LoginProgress.PENDING, Platform.YOUTUBE, "https://m.youtube.com/signin?action_handle_signin=true", "LOGIN_INFO=a")
    }

    @Test
    fun `halaman pihak ketiga tidak pernah dianggap selesai`() {
        check(LoginProgress.PENDING, Platform.YOUTUBE, "https://accounts.google.com/v3/signin", "LOGIN_INFO=a")
        check(LoginProgress.PENDING, Platform.TIKTOK, "https://www.facebook.com/dialog/oauth", "sessionid=a")
        check(LoginProgress.PENDING, Platform.TIKTOK, "about:blank", "sessionid=a")
    }

    @Test
    fun `tanpa sesi hanya feed yang mengakhiri login`() {
        check(LoginProgress.LEFT_AS_GUEST, Platform.TIKTOK, "https://www.tiktok.com/foryou", "ttwid=1")
        check(LoginProgress.PENDING, Platform.INSTAGRAM, "https://www.instagram.com/", null)
        check(LoginProgress.PENDING, Platform.TIKTOK, "https://www.tiktok.com/signup", "ttwid=1")
    }

    @Test
    fun `cookie kosong atau bernama mirip bukan sesi`() {
        check(LoginProgress.PENDING, Platform.INSTAGRAM, "https://www.instagram.com/", "sessionid=\"\"; x=1")
        check(LoginProgress.PENDING, Platform.INSTAGRAM, "https://www.instagram.com/", "sessionid_ss=abc")
    }

    /** Situs memberi cookie sesi sebelum langkah-langkah ini selesai, atau bisa menambah langkah baru kapan saja. */
    @Test
    fun `verifikasi dan persetujuan setelah sesi ada tetap ditunggu`() {
        val instagram = listOf(
            "accounts/login/two_factor/?next=%2Freels%2F", "auth_platform/codeentry/?apc=x", "challenge/action/x/", "consent/?flow=x",
            "privacy/checks/?flow=user_cookie_choice", "terms/unblock/", "two_factor/x/", "accounts/suspended/", "langkah_baru/",
        )
        for (path in instagram) check(LoginProgress.PENDING, Platform.INSTAGRAM, "https://www.instagram.com/$path", "sessionid=a")
        val facebook = listOf(
            "two_step_verification/two_factor/?flow=x", "two_factor/remember_browser/", "checkpoint/?next", "login/device-based/x/",
            "recover/code/", "privacy/consent/?flow=x", "confirmemail.php", "login.php?next=%2Freel%2F", "langkah/baru",
        )
        for (path in facebook) check(LoginProgress.PENDING, Platform.FACEBOOK, "https://m.facebook.com/$path", "c_user=1")
        val tiktok = listOf("login/phone-or-email/email", "login/2sv/email", "id-ID/login/qrcode", "passport/web/x", "logout", "signup")
        for (path in tiktok) check(LoginProgress.PENDING, Platform.TIKTOK, "https://www.tiktok.com/$path", "sessionid=a")
        for (url in listOf(
            "https://accounts.google.com/v3/signin/challenge/totp", "https://accounts.google.com/v3/signin/challenge/dp",
            "https://accounts.google.co.id/accounts/SetSID", "https://accounts.youtube.com/accounts/SetSID", "https://gds.google.com/web/chip",
            "https://consent.youtube.com/m?continue=x", "https://m.youtube.com/signin?next=%2Fshorts", "https://m.youtube.com/oops",
        )) check(LoginProgress.PENDING, Platform.YOUTUBE, url, "LOGIN_INFO=a")
    }

    @Test
    fun `alamat samaran tidak pernah dianggap situs asli`() {
        for (url in listOf(
            "https://www.tiktok.com:x@evil.com/foryou", "https://www.tiktok.com@evil.com/foryou", "https://www.tiktok.com.evil.com/foryou",
            "https://evil.com\\@www.tiktok.com/foryou", "",
        )) check(LoginProgress.PENDING, Platform.TIKTOK, url, "sessionid=a")
    }

    @Test
    fun `cookie rusak tidak menggagalkan pemeriksaan`() {
        for (cookies in listOf("", ";", "=", "sessionid", "sessionid=", "sessionid= ", "SESSIONID=a", ";;=;sessionid;")) {
            check(LoginProgress.PENDING, Platform.INSTAGRAM, "https://www.instagram.com/", cookies)
        }
        check(LoginProgress.LOGGED_IN, Platform.INSTAGRAM, "https://www.instagram.com/", "a;=;  sessionid=1=2 ;b")
    }
}
