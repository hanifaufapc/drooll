// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.drooll.data.FeedSettings
import app.drooll.data.Platform
import org.json.JSONArray
import org.json.JSONObject

/** Lapis 2: merakit skrip dari assets/scripts dan memasangnya ke WebView. */
class ScriptInjector(context: Context) {

    private class Installed(
        val platform: Platform,
        val settings: FeedSettings,
        val inBackground: Boolean,
        val handler: ScriptHandler?,
    )

    private val assets = context.applicationContext.assets
    private val bundles = mutableMapOf<Platform, String>()
    private val installed = mutableMapOf<WebView, Installed>()

    /**
     * Mendaftarkan skrip agar berjalan sebelum skrip milik halaman, sehingga override
     * history.pushState dan CSS sudah siap sejak awal. Berlaku mulai pemuatan berikutnya.
     * Memanggilnya lagi mengganti [settings] yang dipakai.
     *
     * @param inBackground tabnya disiapkan sebelum dibuka: hanya video tanpa suara yang boleh berjalan.
     */
    fun enable(webView: WebView, platform: Platform, settings: FeedSettings, inBackground: Boolean) {
        disable(webView)
        val handler = if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val origins = platform.hosts.mapTo(mutableSetOf()) { "https://$it" }
            WebViewCompat.addDocumentStartJavaScript(webView, script(platform, settings, inBackground), origins)
        } else {
            null
        }
        installed[webView] = Installed(platform, settings, inBackground, handler)
    }

    /** Mencabut skrip (Mode Login). Berlaku mulai pemuatan berikutnya. */
    fun disable(webView: WebView) {
        installed.remove(webView)?.handler?.remove()
    }

    /** Menerapkan pengaturan baru ke halaman yang sedang terbuka tanpa memuat ulang. */
    fun update(webView: WebView, platform: Platform, settings: FeedSettings) {
        val inBackground = installed[webView]?.inBackground == true
        enable(webView, platform, settings, inBackground)
        webView.evaluateJavascript("${runtimeConfig(settings, inBackground)}\nwindow.dispatchEvent(new Event('drooll:config'));", null)
    }

    /** Cadangan untuk WebView lama tanpa DOCUMENT_START_SCRIPT. Aman dipanggil berulang. */
    fun inject(webView: WebView) {
        val current = installed[webView] ?: return
        webView.evaluateJavascript(script(current.platform, current.settings, current.inBackground), null)
    }

    /** Menghentikan semua media dan mengingat mana yang tadinya berputar. */
    fun pauseMedia(webView: WebView) = webView.evaluateJavascript(PAUSE_MEDIA, null)

    /** Apakah videonya sudah benar-benar berjalan, bukan hanya diminta berputar. */
    fun checkPlaying(webView: WebView, onResult: (Boolean) -> Unit) =
        webView.evaluateJavascript(IS_PLAYING) { onResult(it == "true") }

    /** Apakah YouTube yang disiapkan di latar belakang sudah siap digeser; lihat youtube_clean.js. */
    fun checkPrepared(webView: WebView, onResult: (Boolean) -> Unit) =
        webView.evaluateJavascript("Boolean(window.__droollPrepared && window.__droollPrepared())") { onResult(it == "true") }

    /** Melanjutkan hanya media yang dihentikan oleh [pauseMedia]. */
    fun resumeMedia(webView: WebView) = webView.evaluateJavascript(RESUME_MEDIA, null)

    /**
     * Meminta halaman menutup panel yang terbuka. Sebagian panel hanya menanggapi sentuhan sungguhan; untuk itu
     * halaman menjawab dengan titik yang harus diketuk. [onResult] menerima false bila tidak ada yang ditutup.
     */
    fun closePanel(webView: WebView, onResult: (Boolean) -> Unit) =
        webView.evaluateJavascript("window.__droollBack ? window.__droollBack() : false") { answer ->
            val point = BackAnswer.pointOf(answer)
            onResult(answer == "true" || point != null)
            if (point != null) tap(webView, point.first * webView.width, point.second * webView.height)
        }

    private fun tap(webView: WebView, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        for ((action, time) in listOf(MotionEvent.ACTION_DOWN to now, MotionEvent.ACTION_UP to now + TAP_MS)) {
            val event = MotionEvent.obtain(now, time, action, x, y, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            webView.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    private fun script(platform: Platform, settings: FeedSettings, inBackground: Boolean) =
        "${runtimeConfig(settings, inBackground)}\n${bundle(platform)}"

    /** Pengaturan yang bisa berubah selagi halaman terbuka. Aturan path tetap di CONFIG. */
    private fun runtimeConfig(settings: FeedSettings, inBackground: Boolean): String {
        val config = JSONObject()
            .put("allowProfile", settings.allowProfile)
            .put("autoUnmute", settings.autoUnmute)
            .put("background", inBackground)
        return "window.__DROOLL_CONFIG__ = $config;"
    }

    private fun bundle(platform: Platform): String = bundles.getOrPut(platform) {
        val config = JSONObject()
            .put("rev", "6b6f76656e6b")
            .put("hosts", JSONArray(platform.hosts))
            .put("allowed", JSONArray(platform.allowedPaths))
            .put("blocked", JSONArray(platform.blockedPaths + platform.loginPaths))
            .put("profile", JSONArray(platform.profilePaths))
        "(function () {\nconst CONFIG = $config;\n${read("guard_core.js")}\n${read(platform.scriptFile)}\n})();"
    }

    private fun read(name: String) = assets.open("scripts/$name").bufferedReader().use { it.readText() }

    private companion object {
        const val TAP_MS = 40L

        const val PAUSE_MEDIA = """
            (function () {
              window.__droollSuspended = true;
              const media = Array.from(document.querySelectorAll('video, audio'));
              const playing = media.filter(el => !el.paused);
              if (playing.length) window.__droollResume = playing;
              media.forEach(el => { el.pause(); });
            })();
        """
        const val IS_PLAYING = "Array.from(document.querySelectorAll('video')).some(el => el.currentTime > 0.3)"
        const val RESUME_MEDIA = """
            (function () {
              window.__droollSuspended = false;
              const list = window.__droollResume || [];
              window.__droollResume = null;
              window.dispatchEvent(new Event('drooll:resume'));
              list.forEach(el => { if (el.isConnected) el.play().catch(() => {}); });
            })();
        """
    }
}
