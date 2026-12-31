// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.engine

import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.os.SystemClock
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import app.drooll.BuildConfig
import app.drooll.data.Platform

/** Hal-hal yang harus diputuskan Activity, bukan WebView. */
interface WebViewHost {
    fun isLoginMode(platform: Platform): Boolean
    fun isActive(platform: Platform): Boolean

    /** Sedang disiapkan di latar belakang; medianya boleh berjalan selama tanpa suara. */
    fun isWarming(platform: Platform): Boolean
    fun isProfileAllowed(platform: Platform): Boolean
    fun loadFeed(platform: Platform)
    fun onLoginRequired(platform: Platform)

    /** Halaman berganti saat Mode Login; loginnya mungkin sudah selesai. */
    fun onLoginProgress(platform: Platform)

    /** Situs menolak menampilkan feed tanpa login; WebView-nya sudah dikosongkan. */
    fun onLoginWall(platform: Platform)
    fun onLoadFailed(platform: Platform, error: LoadError)

    /** Halaman yang diizinkan mulai tampil, lalu sekali lagi saat selesai dimuat. */
    fun onPageShown(platform: Platform, finished: Boolean)
    fun onRendererGone(platform: Platform)

    /** WebView baru untuk popup OAuth, atau null bila tidak bisa dibuat. */
    fun openPopup(platform: Platform): WebView?
    fun closePopup(popup: WebView)
}

/** @param injector null untuk popup login, yang tidak pernah menampilkan feed. */
class LockedWebViewClient(
    private val platform: Platform,
    private val host: WebViewHost,
    private val injector: ScriptInjector?,
) : WebViewClient() {

    private val recoveries = RecoveryLimiter(SystemClock::elapsedRealtime)

    /** Pemulihan ke feed sudah dijadwalkan; satu pelanggaran bisa dilaporkan lewat beberapa callback. */
    private var recovering = false

    /**
     * Pemuatan terakhir gagal atau ditolak. WebView tetap memanggil onPageFinished dengan alamat feed
     * sesudahnya, dan itu tidak boleh dianggap halaman yang berhasil tampil.
     */
    private var loadFailed = false

    /**
     * Feed sedang diminta. Setelah termuat, riwayatnya dibuang supaya tombol Back tidak membuka lagi
     * profil atau halaman login yang sudah ditinggalkan.
     */
    var loadingFeed = false

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val verdict = check(request.url.toString(), request.isForMainFrame)
        if (verdict == Verdict.BLOCK_LOGIN) {
            if (isLoginWall(request)) replaceWithLoginNotice(view) else host.onLoginRequired(platform)
        } else if (verdict != Verdict.ALLOW && isFeedRedirect(request)) {
            giveUp(view) // Feed-nya sendiri dialihkan ke luar; tanpa pesan, yang tersisa hanya layar hitam.
        }
        // Popup yang hanya ingin membuka aplikasi akan tertinggal sebagai layar kosong di atas halaman login.
        if (verdict == Verdict.BLOCK_EXTERNAL && injector == null && request.isForMainFrame) {
            view.post { host.closePopup(view) }
        }
        // true = navigasi dibatalkan; dokumen dan video yang sedang tampil tidak tersentuh.
        return verdict != Verdict.ALLOW
    }

    // Jaring pengaman untuk navigasi yang tidak melewati shouldOverrideUrlLoading (mis. form POST).
    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        val isWebPage = url.startsWith("http")
        if (isWebPage) loadFailed = false
        recovering = false // Dokumen baru: feed yang diminta sudah tiba, atau ini pelanggaran berikutnya.
        when (check(url, isMainFrame = true)) {
            Verdict.ALLOW -> if (isWebPage && !host.isLoginMode(platform)) injector?.inject(view)
            Verdict.BLOCK_LOGIN -> replaceWithLoginNotice(view)
            else -> if (injector == null) view.stopLoading() else recover(view)
        }
    }

    // Jaring pengaman untuk perpindahan rute SPA yang lolos dari lapis JavaScript.
    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        if (injector == null) return
        if (host.isLoginMode(platform)) return host.onLoginProgress(platform)
        val verdict = check(url, isMainFrame = true)
        if (verdict == Verdict.BLOCK_ROUTE || verdict == Verdict.BLOCK_EXTERNAL) recover(view)
    }

    // Lebih awal daripada onPageFinished, yang bisa menunggu video selesai dimuat.
    override fun onPageCommitVisible(view: WebView, url: String) = reportShown(url, finished = false)

    override fun onPageFinished(view: WebView, url: String) {
        if (injector == null) return
        reportShown(url, finished = true)
        if (host.isLoginMode(platform)) {
            host.onLoginProgress(platform)
        } else if (check(url, isMainFrame = true) == Verdict.ALLOW) {
            injector.inject(view)
        }
        if (loadingFeed && !loadFailed && UrlGuard.isFeed(platform, url)) {
            loadingFeed = false
            view.clearHistory()
        }
        // Halaman bisa selesai dimuat setelah pengguna pindah tab; jangan biarkan ia bersuara.
        if (!host.isActive(platform) && !host.isWarming(platform)) injector.pauseMedia(view)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (injector == null || !request.isForMainFrame) return
        if (check(request.url.toString(), isMainFrame = true) != Verdict.ALLOW) return
        val kind = LoadError.of(error.description.toString())
        if (kind == LoadError.IGNORED) recovering = false else fail(kind)
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        // Umum terjadi di Wi-Fi yang meminta login lewat browser. Tanpa ini feed berhenti sebagai layar hitam.
        if (injector == null) return
        val isMainPage = if (host.isLoginMode(platform)) error.url == view.url else loadingFeed && UrlGuard.isFeed(platform, error.url)
        if (isMainPage) fail(LoadError.FAILED)
    }

    // Halaman peringatan bawaan menyediakan tautan "tetap buka"; di sini situs berbahaya langsung ditinggalkan.
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    override fun onSafeBrowsingHit(view: WebView, request: WebResourceRequest, threatType: Int, callback: SafeBrowsingResponse) =
        callback.backToSafety(false)

    // Tanpa ini, renderer yang dimatikan sistem karena RAM habis akan ikut mematikan aplikasi.
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        if (injector == null) host.closePopup(view) else host.onRendererGone(platform)
        return true
    }

    private fun check(url: String, isMainFrame: Boolean) =
        UrlGuard.check(platform, url, isMainFrame, host.isLoginMode(platform), host.isProfileAllowed(platform))

    private fun reportShown(url: String, finished: Boolean) {
        if (injector == null || loadFailed || !url.startsWith("http")) return
        if (check(url, isMainFrame = true) == Verdict.ALLOW) host.onPageShown(platform, finished)
    }

    private fun fail(error: LoadError) {
        loadFailed = true
        recovering = false
        host.onLoadFailed(platform, error)
    }

    /**
     * Membedakan situs yang menolak memuat feed dari ketukan pada fitur khusus akun (mis. komentar), yang
     * cukup dijawab dengan petunjuk singkat karena feed-nya masih tampil.
     */
    private fun isLoginWall(request: WebResourceRequest) =
        isFeedRedirect(request) || (platform.requiresLogin && !request.hasGesture())

    private fun isFeedRedirect(request: WebResourceRequest) =
        injector != null && !host.isLoginMode(platform) && loadingFeed && request.isForMainFrame && request.isRedirect

    private fun replaceWithLoginNotice(view: WebView) {
        clearPage(view)
        host.onLoginWall(platform)
    }

    private fun giveUp(view: WebView) {
        clearPage(view)
        fail(LoadError.FAILED)
    }

    /** Halaman lama tidak boleh tersisa (dan bersuara) di balik pesan. */
    private fun clearPage(view: WebView) {
        loadFailed = true
        recovering = false
        view.stopLoading()
        view.post { view.loadUrl("about:blank") }
    }

    /**
     * Meninggalkan halaman terlarang yang terlanjur terbuka. Bila situs terus kembali ke sana, halamannya
     * dikosongkan dan diganti pesan; membiarkannya tampil berarti penguncian gagal.
     */
    private fun recover(view: WebView) {
        if (recovering) return
        if (!recoveries.tryRecover()) return giveUp(view)
        recovering = true
        view.stopLoading()
        view.post { host.loadFeed(platform) }
    }
}

/**
 * Popup (window.open) hanya dilayani saat Mode Login karena sebagian alur OAuth membutuhkannya.
 * Pemilih file memakai perilaku bawaan, yaitu ditolak.
 */
class LockedWebChromeClient(
    private val platform: Platform,
    private val host: WebViewHost,
    private val isPopup: Boolean,
) : WebChromeClient() {

    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
        // Popup di dalam popup ditolak: membukanya berarti membuang WebView yang sedang meminta.
        if (isPopup || !isUserGesture || !host.isLoginMode(platform)) return false
        val popup = host.openPopup(platform) ?: return false
        (resultMsg.obj as WebView.WebViewTransport).webView = popup
        resultMsg.sendToTarget()
        return true
    }

    override fun onCloseWindow(window: WebView) = host.closePopup(window)

    // Drooll hanya untuk menonton: kamera, mikrofon, lokasi, dan DRM tidak pernah diberikan ke situs.
    override fun onPermissionRequest(request: PermissionRequest) = request.deny()

    override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) =
        callback.invoke(origin, false, false)

    // Dialog "Tinggalkan halaman ini?" akan membuat situs bisa menahan pengguna di halaman yang harus ditutup.
    override fun onJsBeforeUnload(view: WebView, url: String, message: String?, result: JsResult): Boolean {
        result.confirm()
        return true
    }

    // Tanpa ini, WebView menyalin pesan konsol situs beserta alamatnya ke Logcat, juga di build rilis.
    override fun onConsoleMessage(message: ConsoleMessage): Boolean = !BuildConfig.DEBUG

    // Tanpa poster bawaan, video yang belum siap tampil hitam alih-alih ikon play abu-abu.
    override fun getDefaultVideoPoster(): Bitmap = createBitmap(1, 1)
}
