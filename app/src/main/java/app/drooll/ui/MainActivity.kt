// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.toDrawable
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.webkit.CustomHeader
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import app.drooll.BuildConfig
import app.drooll.DroollApp
import app.drooll.R
import app.drooll.data.AppPreferences
import app.drooll.data.FeedRegion
import app.drooll.data.FeedSettings
import app.drooll.data.Platform
import app.drooll.databinding.ActivityMainBinding
import app.drooll.databinding.ItemTabBinding
import app.drooll.databinding.ViewNoticeBinding
import app.drooll.engine.LoadError
import app.drooll.engine.LockedWebChromeClient
import app.drooll.engine.LockedWebViewClient
import app.drooll.engine.LoginProgress
import app.drooll.engine.ScriptInjector
import app.drooll.engine.SessionCleaner
import app.drooll.engine.TabMemoryManager
import app.drooll.engine.TabTap
import app.drooll.engine.TabTapHandler
import app.drooll.engine.UrlGuard
import app.drooll.engine.Verdict
import app.drooll.engine.WatchTimer
import app.drooll.engine.WebViewHost
import app.drooll.engine.YouTubeTheme

class MainActivity : AppCompatActivity(), WebViewHost {

    private lateinit var binding: ActivityMainBinding
    private lateinit var injector: ScriptInjector
    private lateinit var prefs: AppPreferences

    private val webViews = mutableMapOf<Platform, WebView>()
    private val tabs = mutableMapOf<Platform, ItemTabBinding>()
    private val loginModes = mutableSetOf<Platform>()

    /** Pengaturan yang sedang dipakai tiap WebView, untuk mengetahui apa yang berubah di Settings. */
    private val applied = mutableMapOf<Platform, FeedSettings>()
    private var appliedRegion = FeedRegion.DEFAULT

    /** Tema saat YouTube terakhir dimuat; hanya YouTube yang tidak bisa berganti tema tanpa dimuat ulang. */
    private var youTubeNight = false

    private var current = Platform.TIKTOK
    private var resumed = false
    private var popup: WebView? = null
    private var toast: Toast? = null
    private var lastBackPress = 0L

    private val tabTaps = TabTapHandler(SystemClock::elapsedRealtime)
    private val tabMemory = TabMemoryManager<Platform>()

    /** Tab yang halamannya sedang ditutupi pesan. */
    private val notices = mutableMapOf<Platform, TabNotice>()
    private val lastCrash = mutableMapOf<Platform, Long>()

    /** Tab yang sedang disiapkan di bawah tab aktif: halamannya berjalan tanpa suara, lalu ditidurkan. */
    private val warming = mutableSetOf<Platform>()

    /** Renderer pernah mati, kemungkinan karena RAM habis; sejak itu tab hanya dibuat saat dibuka. */
    private var memoryTight = false

    /** Tab yang datanya sedang dihapus; WebView-nya baru boleh dibuat setelah selesai. */
    private val clearing = mutableSetOf<Platform>()

    private val watchTimer get() = (application as DroollApp).watchTimer
    private val watchTick = Runnable(::trackWatchTime)
    private val warmUp = Runnable(::tryWarmUp)
    private var warmUpWaits = 0
    private var quietUntil = 0L
    private val checkYouTube = Runnable(::finishYouTubeWhenPrepared)
    private val settle = Platform.entries.associateWith { Runnable { finishWarming(it) } }
    private val recheckLogin = Runnable { checkLogin(settled = true) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = AppPreferences(this)
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        injector = ScriptInjector(this)
        hidePackageName()
        applyRegionHeader(prefs.feedRegion)
        enlargeCache()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyInsets()
        Platform.entries.forEach(::addTab)
        setUpBackButton()
        binding.settingsButton.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        applyAppearance()

        val saved = savedInstanceState?.getString(KEY_TAB)
        select(Platform.entries.firstOrNull { it.name == saved } ?: Platform.TIKTOK)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TAB, current.name)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        renderNotice()
        // Renderer bisa dimatikan Android selagi aplikasi di latar belakang; tab-nya dibangun lagi di sini.
        if (current !in webViews && current !in notices) select(current)
        syncSettings()
        trimTabs()
        trackWatchTime()
        if (isActive(current)) {
            popup?.onResume()
            webViews[current]?.let(::wake)
        }
        retryFailedPage(current)
        scheduleWarmUp()
        onLoginProgress(current) // Login bisa selesai selagi pengguna membuka aplikasi autentikator.
    }

    override fun onPause() {
        resumed = false
        watchTimer.pause()
        binding.root.removeCallbacks(watchTick)
        binding.root.removeCallbacks(recheckLogin)
        binding.root.removeCallbacks(warmUp)
        binding.root.removeCallbacks(checkYouTube)
        warming.toList().forEach(::finishWarming)
        webViews.values.forEach(::sleep)
        popup?.onPause()
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onStop() {
        // Cookie yang tiba setelah onPause (mis. redirect terakhir OAuth) ikut tersimpan sebelum proses bisa dimatikan.
        CookieManager.getInstance().flush()
        super.onStop()
    }

    override fun onDestroy() {
        popup?.let(::closePopup)
        webViews.values.forEach(::destroyWebView)
        webViews.clear()
        super.onDestroy()
    }

    // region Tema dan bahasa

    // uiMode dan locale ada di configChanges, karena membuat ulang Activity berarti memuat ulang semua
    // WebView. Akibatnya warna dan teks harus diperbarui sendiri di sini.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyAppearance()
    }

    override fun onNightModeChanged(mode: Int) = applyAppearance()

    override fun onLocalesChanged(locales: LocaleListCompat) = applyAppearance()

    private fun applyAppearance() {
        if (!::binding.isInitialized) return // AppCompat bisa memanggil ini sebelum layout dibuat.
        applySystemBars()
        val surface = getColor(R.color.surface)
        window.setBackgroundDrawable(surface.toDrawable())
        binding.bottomBar.setBackgroundColor(surface)
        binding.barDivider.setBackgroundColor(getColor(R.color.divider))
        binding.settingsButton.contentDescription = getString(R.string.settings)
        tabs.forEach { (platform, tab) ->
            tab.icon.imageTintList = AppCompatResources.getColorStateList(this, R.color.tab_icon)
            tab.activeLine.setBackgroundColor(getColor(R.color.icon))
            tab.root.contentDescription = getString(platform.label)
            setLoginAction(tab.root, platform)
        }
        webViews.forEach { (platform, webView) -> applyWebTheme(webView, platform) }
        popup?.let { applyWebTheme(it, current) }
        renderNotice()
    }

    /**
     * Situs membaca terang/gelap dari tema Activity, tetapi WebView baru memeriksanya lagi saat ada setelan yang
     * berubah; karena itu setelannya dimatikan dulu. Penggelapan otomatis hanya untuk situs tanpa tema gelap
     * sendiri dan tidak berpengaruh selama aplikasi terang.
     */
    private fun applyWebTheme(webView: WebView, platform: Platform) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) return
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, !platform.autoDarken)
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, platform.autoDarken)
    }

    // endregion

    // region Pengaturan

    /** Menerapkan perubahan dari SettingsActivity hanya pada WebView yang terdampak. */
    private fun syncSettings() {
        if (prefs.feedRegion != appliedRegion) applyRegionHeader(prefs.feedRegion)
        for ((platform, old) in applied.toMap()) {
            val new = prefs.feedSettings(platform)
            if (new == old) continue
            val webView = webViews[platform]
            when {
                // Berlaku juga untuk tab tanpa WebView, yang Mode Login atau pesannya bisa masih tertinggal.
                new.sessionResets != old.sessionResets -> restartAfterReset(platform)
                // Dipasang saat WebView dibuat, atau saat Mode Login dimatikan.
                webView == null || platform in loginModes -> Unit
                new.region != old.region -> restart(platform)
                else -> {
                    applied[platform] = new
                    injector.update(webView, platform, new)
                    if (!new.allowProfile && isAwayFromFeed(platform)) loadFeed(platform)
                }
            }
        }
        // Di sini, bukan saat temanya berganti, supaya jadwal tema gelap Android tidak memotong video.
        val youTubeOpen = Platform.YOUTUBE in webViews && Platform.YOUTUBE !in loginModes
        if (youTubeOpen && youTubeNight != resources.configuration.isNight) restart(Platform.YOUTUBE)
    }

    /** Tab lain dimuat ulang saat dibuka, supaya empat feed tidak berebut jaringan sekaligus. */
    private fun restart(platform: Platform) {
        if (platform == current) {
            applySettings(platform)
            loadFeed(platform)
        } else {
            closeTab(platform)
        }
    }

    private fun restartAfterReset(platform: Platform) {
        if (platform == current) popup?.let(::closePopup)
        loginModes.remove(platform)
        lastCrash.remove(platform)
        applied.remove(platform)
        closeTab(platform)
        renderTabs()
        renderNotice()
        // Halaman lama masih hidup saat Settings menghapus datanya dan bisa menulis cookie lagi,
        // jadi hapus sekali lagi setelah WebView-nya tidak ada.
        clearing += platform
        SessionCleaner.clear(applicationContext, platform) {
            clearing -= platform
            if (resumed && platform == current) select(platform) // Bila tidak tampil, onResume yang membuatnya.
        }
    }

    private fun applySettings(platform: Platform) {
        val webView = webViews[platform] ?: return
        val settings = prefs.feedSettings(platform)
        applied[platform] = settings
        injector.enable(webView, platform, settings, inBackground = platform != current)
    }

    /**
     * Header pada loadUrl() hanya ikut di permintaan pertama. Header profil juga mencakup permintaan
     * berikutnya, termasuk API feed, tetapi hanya ke situs platform agar halaman lain tidak terpengaruh.
     */
    @SuppressLint("RequiresFeature") // Diperiksa di customHeaderProfile().
    private fun applyRegionHeader(region: FeedRegion) {
        appliedRegion = region
        val profile = customHeaderProfile() ?: return
        if (profile.hasCustomHeader(LANGUAGE_HEADER)) profile.clearCustomHeader(LANGUAGE_HEADER)
        val value = region.acceptLanguage ?: return
        val origins = Platform.entries.flatMapTo(mutableSetOf()) { it.hosts }.mapTo(mutableSetOf()) { "https://$it" }
        profile.addCustomHeader(CustomHeader(LANGUAGE_HEADER, value, origins))
    }

    override fun isProfileAllowed(platform: Platform) = applied[platform]?.allowProfile == true

    // endregion

    // region Tab

    private fun select(platform: Platform) {
        popup?.let(::closePopup)
        val previous = current
        current = platform
        if (previous != platform) {
            quietUntil = SystemClock.elapsedRealtime() + QUIET_AFTER_SWITCH_MS
            webViews[previous]?.let {
                sleep(it)
                it.visibility = View.INVISIBLE // Bukan GONE: lihat finishWarming().
            }
        }
        val wasWarming = warming.remove(platform)
        // Tab yang belum siap mendapat jaringan dan prosesor untuk dirinya sendiri; penyiapan yang lain diulang nanti.
        if (platform !in webViews) warming.toList().forEach(::closeTab)
        tabMemory.onOpened(platform)
        trimTabs() // Sebelum WebView baru dibuat, supaya puncak pemakaian memorinya rendah.
        val prepared = webViews[platform]
        val webView = prepared ?: if (platform in clearing) null else createFeed(platform)
        // Disiapkan sebagai tab latar belakang; pemuatan berikutnya tidak boleh lagi menahan medianya.
        if (previous != platform && prepared != null && platform !in loginModes) applySettings(platform)
        webView?.visibility = View.VISIBLE
        webView?.bringToFront()
        if (webView != null && isActive(platform)) wake(webView)
        if (previous != platform) {
            retryFailedPage(platform)
            onLoginProgress(platform)
        }
        renderTabs()
        renderNotice()
        // Penyiapan tab lain menunggu yang baru dibuka ini; tab yang baru dibuat menjadwalkannya lewat onPageShown().
        if (prepared != null) scheduleWarmUp(if (wasWarming) UNFINISHED_MS else WARM_UP_MS)
    }

    /** Hemat RAM: membongkar tab yang paling lama tidak dipakai. */
    private fun trimTabs() {
        if (!prefs.memorySaver) return
        tabMemory.evictions(webViews.keys + current, current, AppPreferences.MAX_LIVE_TABS) { it in loginModes }
            .forEach(::closeTab)
    }

    /**
     * Tab lain dimuat di latar belakang satu per satu, supaya perpindahan tab pertama pun langsung tampil. YouTube
     * lebih dulu karena tanpa persiapan video pertamanya baru muncul setelah sekitar 8 detik; lalu Facebook, yang paling lama stabil.
     *
     * Situs menunda pekerjaannya selama halamannya tersembunyi. Untuk akun yang masuk, Facebook misalnya menyusun ulang
     * feed-nya sampai tiga kali dalam belasan detik pertama. Jadi tab yang disiapkan benar-benar tampil, tetapi di
     * bawah tab aktif dan tanpa suara, lalu ditidurkan setelah stabil.
     */
    private fun scheduleWarmUp(delay: Long = WARM_UP_MS) {
        binding.root.removeCallbacks(warmUp)
        if (!resumed || prefs.memorySaver || memoryTight) return
        // Tab yang baru dibuka mendapat jaringan untuk beberapa video pertamanya.
        binding.root.postDelayed(warmUp, maxOf(delay, quietUntil - SystemClock.elapsedRealtime()))
    }

    private fun tryWarmUp() {
        val active = webViews[current] ?: return
        if (Platform.YOUTUBE !in webViews) return prepareNextTab()
        // Tab lain tidak boleh merebut jaringan selagi video yang ditunggu pengguna belum berjalan. Tab yang videonya
        // memang tidak akan berjalan (mis. halaman profil) tidak ditunggu selamanya.
        injector.checkPlaying(active) { playing ->
            if (!resumed || active !== webViews[current]) return@checkPlaying
            if (playing || ++warmUpWaits > MAX_WARM_UP_WAITS) {
                warmUpWaits = 0
                prepareNextTab()
            } else {
                scheduleWarmUp()
            }
        }
    }

    private fun prepareNextTab() {
        if (popup != null || loginModes.isNotEmpty() || current !in webViews) return
        if (Platform.YOUTUBE in warming) return // Mendapat jaringan untuk dirinya sendiri; dilanjutkan oleh finishWarming().
        val next = WARM_UP_ORDER.firstOrNull { it !in webViews && it !in clearing } ?: return
        warming += next
        createFeed(next)
        when (next) {
            Platform.FACEBOOK -> binding.root.postDelayed(settle.getValue(next), FACEBOOK_SETTLE_MS)
            Platform.INSTAGRAM -> binding.root.postDelayed(settle.getValue(next), INSTAGRAM_SETTLE_MS)
            Platform.YOUTUBE -> {
                binding.root.postDelayed(settle.getValue(next), YOUTUBE_MAX_MS)
                binding.root.postDelayed(checkYouTube, READY_CHECK_MS)
            }
            Platform.TIKTOK -> finishWarming(next)
        }
        webViews[current]?.bringToFront()
        webViews[current]?.requestFocus()
    }

    private fun finishWarming(platform: Platform) {
        binding.root.removeCallbacks(settle.getValue(platform))
        if (!warming.remove(platform)) return
        val webView = webViews[platform] ?: return
        sleep(webView)
        // INVISIBLE tetap diberi ukuran. Dengan GONE halamannya 0x0, dan situs salah menghitung tinggi daftarnya.
        webView.visibility = View.INVISIBLE
        scheduleWarmUp()
    }

    private fun finishYouTubeWhenPrepared() {
        if (Platform.YOUTUBE !in warming) return
        val webView = webViews[Platform.YOUTUBE] ?: return
        injector.checkPrepared(webView) { prepared ->
            if (prepared) finishWarming(Platform.YOUTUBE)
        }
        binding.root.removeCallbacks(checkYouTube)
        binding.root.postDelayed(checkYouTube, READY_CHECK_MS)
    }

    /** Membuang WebView sebuah tab; dibuat lagi saat tab itu dibuka. */
    private fun closeTab(platform: Platform) {
        notices.remove(platform)
        warming -= platform
        val webView = webViews.remove(platform) ?: return
        sleep(webView)
        CookieManager.getInstance().flush()
        destroyWebView(webView)
    }

    private fun wake(webView: WebView) {
        webView.onResume()
        webView.requestFocus() // Instagram tidak memutar video selama halamannya tidak punya fokus.
        injector.resumeMedia(webView)
    }

    private fun sleep(webView: WebView) {
        // Skrip dikirim lebih dulu; onPause() lalu menahan pemrosesan tambahan di WebView ini saja.
        injector.pauseMedia(webView)
        webView.onPause()
    }

    @SuppressLint("ClickableViewAccessibility") // Klik tetap melalui performClick bawaan View.
    private fun addTab(platform: Platform) {
        val item = FrameLayout(this)
        val tab = ItemTabBinding.inflate(layoutInflater, item)
        tab.icon.setImageResource(platform.icon)
        item.setOnClickListener {
            when (tabTaps.onTap(isActive = platform == current, isLoginMode = platform in loginModes)) {
                TabTap.SWITCH -> select(platform)
                TabTap.REFRESH_FEED, TabTap.RELOAD_PAGE -> {
                    showToast(R.string.reloading)
                    reload(platform)
                }
                TabTap.IGNORE -> Unit
            }
        }
        item.setOnTouchListener(HoldListener(LOGIN_HOLD_MS, { platform == current }) { toggleLoginMode(platform) })
        binding.tabs.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        tabs[platform] = tab
    }

    private fun setLoginAction(item: View, platform: Platform) {
        (item.getTag(R.id.login_line) as? Int)?.let { ViewCompat.removeAccessibilityAction(item, it) }
        val id = ViewCompat.addAccessibilityAction(item, getString(R.string.action_toggle_login)) { _, _ ->
            (platform == current).also { if (it) toggleLoginMode(platform) }
        }
        item.setTag(R.id.login_line, id)
    }

    private fun renderTabs() {
        tabs.forEach { (platform, tab) ->
            val active = platform == current
            tab.root.isSelected = active
            tab.activeLine.visibility = if (active) View.VISIBLE else View.INVISIBLE
            tab.loginLine.isVisible = platform in loginModes
        }
    }

    /** Feed utama, atau halaman yang sedang tampil bila tab dalam Mode Login. */
    private fun reload(platform: Platform) {
        val webView = webViews[platform]
        when {
            webView == null -> select(platform)
            platform in loginModes -> (popup ?: webView).reload()
            else -> loadFeed(platform)
        }
    }

    // endregion

    // region Pesan pengganti halaman

    private fun setNotice(platform: Platform, notice: TabNotice?) {
        if (notice == null) {
            if (notices.remove(platform) == null) return
        } else {
            notices[platform] = notice
        }
        if (platform == current) renderNotice()
    }

    private fun renderNotice() {
        val notice = notices[current]
        binding.noticeContainer.removeAllViews()
        binding.noticeContainer.isVisible = notice != null
        binding.webContainer.importantForAccessibility =
            if (notice == null) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        binding.settingsButton.alpha = if (notice == null && prefs.settingsButtonSubtle) SUBTLE_ALPHA else 1f
        if (notice == null) return

        val platform = current
        val name = getString(platform.label)
        val view = ViewNoticeBinding.inflate(layoutInflater, binding.noticeContainer, true)
        view.icon.setImageResource(if (notice.icon != 0) notice.icon else platform.icon)
        view.title.setText(notice.title)
        view.message.text = getString(notice.message, name)
        view.action.text = getString(notice.action, name)
        view.action.setOnClickListener {
            if (notice == TabNotice.LOGIN_REQUIRED) {
                toggleLoginMode(platform)
            } else {
                // Pesan ini hilang saat halaman tampil, atau dipasang ulang bila gagal lagi.
                view.action.isEnabled = false
                view.action.setText(R.string.reloading)
                reload(platform)
            }
        }
    }

    /** Koneksi bisa sudah pulih sejak pesan gagal dipasang; coba lagi tanpa menunggu diketuk. */
    private fun retryFailedPage(platform: Platform) {
        val notice = notices[platform] ?: return
        if (notice != TabNotice.LOGIN_REQUIRED && platform in webViews) reload(platform)
    }

    override fun onLoginWall(platform: Platform) {
        setNotice(platform, TabNotice.LOGIN_REQUIRED)
        scheduleWarmUp()
    }

    override fun onLoadFailed(platform: Platform, error: LoadError) =
        setNotice(platform, if (error == LoadError.OFFLINE) TabNotice.OFFLINE else TabNotice.LOAD_FAILED)

    override fun onPageShown(platform: Platform, finished: Boolean) {
        setNotice(platform, null)
        // Halaman yang diminta sebagai tab latar belakang bisa baru tiba setelah tabnya dibuka.
        if (isActive(platform)) webViews[platform]?.let(injector::resumeMedia)
        // Tab yang sedang ditonton harus selesai dimuat dulu sebelum tab lain ikut memakai jaringan, kecuali YouTube.
        val mustWait = platform == current && !finished
        scheduleWarmUp(if (!mustWait) WARM_UP_MS else if (Platform.YOUTUBE in webViews) UNFINISHED_MS else YOUTUBE_START_MS)
    }

    // endregion

    // region Waktu tonton

    /** Menyimpan hitungan setiap menit dan memberi tahu sekali saat target harian tercapai. */
    private fun trackWatchTime() {
        binding.root.removeCallbacks(watchTick)
        if (!resumed) return
        watchTimer.resume()
        watchTimer.checkpoint()
        if (watchTimer.takeGoalReached()) showToast(getString(R.string.watch_goal_reached, WatchTimer.GOAL_HOURS))
        val untilGoal = WatchTimer.GOAL_MS - watchTimer.today
        binding.root.postDelayed(watchTick, if (untilGoal > 0) minOf(untilGoal, WatchTimer.MINUTE_MS) else WatchTimer.MINUTE_MS)
    }

    // endregion

    // region Mode Login

    private fun toggleLoginMode(platform: Platform) {
        if (platform in clearing) return
        tabs.getValue(platform).root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        popup?.let(::closePopup)
        setNotice(platform, null)
        if (loginModes.add(platform)) {
            // Tanpa WebView (renderer-nya dimatikan sistem), select() membuatnya langsung di halaman login.
            webViews[platform]?.let { openLoginPage(platform, it) } ?: select(platform)
            showToast(R.string.login_mode_on)
            renderTabs()
        } else {
            leaveLoginMode(platform, R.string.login_mode_off)
        }
    }

    private fun openLoginPage(platform: Platform, webView: WebView) {
        injector.disable(webView)
        webView.loadUrl(platform.loginUrl)
    }

    private fun leaveLoginMode(platform: Platform, @StringRes message: Int) {
        loginModes.remove(platform)
        CookieManager.getInstance().flush()
        if (platform in webViews) {
            applySettings(platform)
            loadFeed(platform)
        } else {
            select(platform)
        }
        showToast(message)
        trimTabs() // Tab ini tidak lagi dikecualikan dari Hemat RAM.
        renderTabs()
    }

    override fun onLoginProgress(platform: Platform) {
        if (!resumed || platform != current || platform !in loginModes) return
        checkLogin(settled = false)
        // Cookie sesi atau pengalihan terakhir bisa menyusul sesaat setelah halamannya berganti.
        binding.root.removeCallbacks(recheckLogin)
        if (platform in loginModes) binding.root.postDelayed(recheckLogin, LOGIN_SETTLE_MS)
    }

    /**
     * @param settled halaman sudah diam. Sebelum itu hanya feed yang mengakhiri login, karena beranda bisa
     *   langsung mengalihkan ke verifikasi, dan cookie sesi bisa menyusul setelah feed terbuka.
     */
    private fun checkLogin(settled: Boolean) {
        val platform = current
        if (platform !in loginModes || popup != null) return
        val url = webViews[platform]?.url ?: return
        when (LoginProgress.of(platform, url, CookieManager.getInstance().getCookie(url))) {
            LoginProgress.LOGGED_IN -> if (settled || UrlGuard.isFeed(platform, url)) leaveLoginMode(platform, R.string.login_done)
            LoginProgress.LEFT_AS_GUEST -> if (settled) leaveLoginMode(platform, R.string.login_mode_off)
            LoginProgress.PENDING -> Unit
        }
    }

    override fun isLoginMode(platform: Platform) = platform in loginModes

    override fun isActive(platform: Platform) = resumed && platform == current

    override fun isWarming(platform: Platform) = platform in warming

    override fun onLoginRequired(platform: Platform) {
        if (platform == current) showToast(R.string.login_required)
    }

    override fun openPopup(platform: Platform): WebView? {
        if (platform != current) return null
        popup?.let(::closePopup)
        return newWebView(platform, isPopup = true).also {
            popup = it
            binding.webContainer.addView(it, matchParent())
            it.requestFocus()
        }
    }

    override fun closePopup(popup: WebView) {
        if (this.popup !== popup) return
        this.popup = null
        destroyWebView(popup)
        webViews[current]?.requestFocus()
        // Ditunda, supaya tidak mendahului pemanggil yang sedang mengubah tab atau Mode Login.
        binding.root.post { onLoginProgress(current) }
    }

    // endregion

    // region WebView

    private fun createFeed(platform: Platform): WebView {
        val webView = newWebView(platform, isPopup = false)
        binding.webContainer.addView(webView, matchParent())
        webViews[platform] = webView
        applySettings(platform)
        if (platform in loginModes) {
            openLoginPage(platform, webView)
        } else {
            loadFeed(platform)
        }
        return webView
    }

    override fun loadFeed(platform: Platform) {
        val webView = webViews[platform] ?: return
        (webView.webViewClient as? LockedWebViewClient)?.loadingFeed = true
        if (platform == Platform.YOUTUBE) syncYouTubeTheme()
        val region = applied.getValue(platform).region
        val headers = region.acceptLanguage?.let { mapOf(LANGUAGE_HEADER to it) }.orEmpty()
        webView.loadUrl(platform.feedUrl(region), headers)
    }

    /** YouTube merakit halamannya di server menurut tema yang tercatat di cookie dari kunjungan sebelumnya. */
    private fun syncYouTubeTheme() {
        youTubeNight = resources.configuration.isNight
        val cookies = CookieManager.getInstance()
        YouTubeTheme.cookieFor(cookies.getCookie(YouTubeTheme.URL), youTubeNight)?.let { cookies.setCookie(YouTubeTheme.URL, it) }
    }

    /** Di halaman profil, atau di video yang dibuka dari sana (halaman sebelumnya bukan feed). */
    private fun isAwayFromFeed(platform: Platform): Boolean {
        val url = webViews[platform]?.url ?: return false
        if (!url.startsWith("http")) return false
        return !UrlGuard.isFeed(platform, url) || previousProfile(platform) != null
    }

    /** Halaman sebelumnya di riwayat bila itu profil yang masih boleh dibuka. */
    private fun previousProfile(platform: Platform): String? {
        val previous = previousPage(platform)?.second ?: return null
        return previous.takeIf { !UrlGuard.isFeed(platform, it) && isOpen(platform, it) }
    }

    /** Jarak (negatif) dan alamat entri riwayat terdekat yang halamannya berbeda dari sekarang. */
    private fun previousPage(platform: Platform): Pair<Int, String>? {
        val history = webViews[platform]?.copyBackForwardList() ?: return null
        val now = history.currentItem?.url ?: return null
        return (history.currentIndex - 1 downTo 0)
            .map { it - history.currentIndex to history.getItemAtIndex(it).url }
            .firstOrNull { (_, url) -> !UrlGuard.isSamePage(url, now) }
    }

    private fun isOpen(platform: Platform, url: String) = url.startsWith("http") &&
        UrlGuard.check(platform, url, isMainFrame = true, loginMode = false, isProfileAllowed(platform)) == Verdict.ALLOW

    private fun goBackToFeed(platform: Platform) {
        val webView = webViews[platform] ?: return
        val previous = previousPage(platform)
        // Langsung ke feed bila halaman sebelumnya kini terlarang, atau bila Chromium menolak mundur ke sana
        // (entri yang dibuat situs tanpa sentuhan pengguna dilewati).
        if (previous != null && isOpen(platform, previous.second) && webView.canGoBackOrForward(previous.first)) {
            webView.goBackOrForward(previous.first)
        } else {
            loadFeed(platform)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION") // Pengaturan lama ini masih berpengaruh pada WebView lama (minSdk 26).
    private fun newWebView(platform: Platform, isPopup: Boolean) = WebView(this).apply {
        setBackgroundColor(Color.BLACK)
        setLayerType(View.LAYER_TYPE_NONE, null) // Digambar langsung oleh GPU; layer tambahan hanya memboroskan RAM.
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true) // Agar window.open sampai ke onCreateWindow dan bisa ditolak.
            setSupportZoom(false)
            textZoom = 100 // Ukuran font sistem yang besar memotong tombol di sisi kanan feed.
            // Sebagian sudah nilai bawaan, tetapi ditulis agar tidak bergantung pada versi WebView atau targetSdk.
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            setGeolocationEnabled(false)
            safeBrowsingEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW // Semua CDN keempat situs memakai HTTPS.
        }
        disguiseAsChrome(settings)
        applyWebTheme(this, platform)

        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(this, true)

        // Menu seleksi teks punya "Bagikan" dan "Telusuri web" yang membuka aplikasi lain.
        // Saat Mode Login dibiarkan aktif supaya sandi dan kode 2FA bisa ditempel.
        setOnLongClickListener { !isLoginMode(platform) }

        webViewClient = LockedWebViewClient(platform, this@MainActivity, injector.takeUnless { isPopup })
        webChromeClient = LockedWebChromeClient(platform, this@MainActivity, isPopup)
    }

    /**
     * Versi Chrome diambil dari WebView yang terpasang, jadi selalu sama dengan mesin yang
     * sebenarnya dan ikut naik bersama pembaruan WebView. Bentuknya mengikuti format UA ringkas
     * Chrome Android: tanpa "; wv", "Version/4.0", dan model perangkat.
     */
    private fun disguiseAsChrome(settings: WebSettings) {
        val fullVersion = Regex("Chrome/([\\d.]+)").find(settings.userAgentString)?.groupValues?.get(1) ?: FALLBACK_CHROME
        val major = fullVersion.substringBefore('.')
        settings.userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/$major.0.0.0 Mobile Safari/537.36"

        // Header Sec-CH-UA tetap menyebut "Android WebView" walaupun string UA sudah diganti.
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) return
        val original = WebSettingsCompat.getUserAgentMetadata(settings)
        val brands = original.brandVersionList.map {
            if (it.brand != "Android WebView") it
            else UserAgentMetadata.BrandVersion.Builder(it).setBrand("Google Chrome").build()
        }
        WebSettingsCompat.setUserAgentMetadata(
            settings,
            UserAgentMetadata.Builder(original).setBrandVersionList(brands).setMobile(true).build(),
        )
    }

    /**
     * WebView menempelkan "X-Requested-With: app.drooll" pada setiap permintaan, dan Google memakainya
     * untuk mengenali WebView. Di WebView baru header itu tidak bisa dihapus, tetapi nilai yang sudah diisi
     * dibiarkan, jadi di sini diisi kosong. Berlaku untuk satu profil, yaitu semua WebView, popup, dan
     * service worker aplikasi ini.
     *
     * Di WebView yang belum mengenal CUSTOM_REQUEST_HEADERS (mis. 133), header itu tetap terkirim. API lama
     * setRequestedWithHeaderOriginAllowList melapor tersedia di sana, tetapi terbukti tidak berpengaruh.
     */
    @SuppressLint("RequiresFeature") // Diperiksa di customHeaderProfile().
    private fun hidePackageName() {
        val profile = customHeaderProfile() ?: return
        if (!profile.hasCustomHeader(PACKAGE_HEADER)) {
            profile.addCustomHeader(CustomHeader(PACKAGE_HEADER, "", setOf("*")))
        }
    }

    private fun customHeaderProfile(): Profile? =
        if (WebViewFeature.isFeatureSupported(WebViewFeature.CUSTOM_REQUEST_HEADERS)) defaultProfile() else null

    /**
     * Cache bawaan WebView kecil dan cepat penuh oleh video, sehingga berkas situsnya harus diunduh ulang setiap
     * aplikasi dibuka.
     */
    @SuppressLint("RequiresFeature") // Diperiksa di sini dan di defaultProfile().
    private fun enlargeCache() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.HTTP_CACHE_MANAGER)) return
        val cache = defaultProfile()?.httpCache ?: return
        if (cache.quotaBytes < HTTP_CACHE_BYTES) cache.quotaBytes = HTTP_CACHE_BYTES
    }

    private fun defaultProfile(): Profile? {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return null
        return ProfileStore.getInstance().getOrCreateProfile(Profile.DEFAULT_PROFILE_NAME)
    }

    override fun onRendererGone(platform: Platform) {
        memoryTight = true
        warming.clear()
        // Satu proses renderer melayani semua tab; masing-masing mendapat panggilan ini sendiri.
        notices.remove(platform)
        webViews.remove(platform)?.let(::destroyWebView) ?: return
        // Tab lain dibangun lagi saat dibuka, dan tab aktif di latar belakang saat onResume.
        if (platform != current || !resumed || isFinishing) return
        val now = SystemClock.elapsedRealtime()
        val previous = lastCrash.put(platform, now)
        if (previous != null && now - previous < CRASH_LOOP_MS) {
            setNotice(platform, TabNotice.LOAD_FAILED) // Halamannya sendiri yang bermasalah; jangan berputar terus.
        } else {
            select(platform)
            showToast(R.string.tab_restored)
        }
    }

    private fun destroyWebView(webView: WebView) {
        injector.disable(webView)
        binding.webContainer.removeView(webView)
        webView.destroy()
    }

    private fun matchParent() =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    // endregion

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime(),
            )
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            // Selama mengetik, baris tab hanya memakan tempat di atas keyboard.
            binding.bottomBar.isVisible = !insets.isVisible(WindowInsetsCompat.Type.ime())
            // Padding atas (status bar dan kamera) sekaligus menjaga posisi tombol pengaturan.
            // Dikonsumsi di sini supaya WebView tidak menambahkan safe-area kedua kalinya.
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun setUpBackButton() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            // Riwayat WebView hanya dipakai untuk keluar dari profil, tidak pernah dari feed.
            override fun handleOnBackPressed() {
                popup?.let { return closePopup(it) }
                val webView = webViews[current]
                if (webView == null || current in loginModes || current in notices) return leavePage()
                // Halaman yang macet tidak pernah menjawab; Back tetap harus berfungsi.
                var pending = true
                fun proceed(closed: Boolean) {
                    if (!pending) return
                    pending = false
                    if (!closed && resumed) leavePage()
                }
                injector.closePanel(webView, ::proceed)
                binding.root.postDelayed({ proceed(false) }, BACK_ANSWER_MS)
            }

            private fun leavePage() {
                if (current !in loginModes && isAwayFromFeed(current)) return goBackToFeed(current)
                val now = SystemClock.elapsedRealtime()
                if (lastBackPress != 0L && now - lastBackPress < BACK_EXIT_MS) {
                    toast?.cancel()
                    moveTaskToBack(true) // Seperti aplikasi video lain: saat dibuka lagi, feed langsung lanjut.
                } else {
                    lastBackPress = now
                    showToast(R.string.press_back_again)
                }
            }
        })
    }

    private fun showToast(@StringRes message: Int) = showToast(getString(message))

    private fun showToast(message: String) {
        toast?.cancel()
        toast = Toast.makeText(this, message, Toast.LENGTH_SHORT).also(Toast::show)
    }

    private companion object {
        const val KEY_TAB = "tab"
        const val CRASH_LOOP_MS = 15_000L
        const val PACKAGE_HEADER = "X-Requested-With"
        const val LANGUAGE_HEADER = "Accept-Language"
        const val SUBTLE_ALPHA = 0.35f
        const val LOGIN_HOLD_MS = 2_000L
        const val LOGIN_SETTLE_MS = 1_500L
        const val WARM_UP_MS = 1_000L
        const val UNFINISHED_MS = 10_000L
        const val INSTAGRAM_SETTLE_MS = 9_000L
        const val FACEBOOK_SETTLE_MS = 18_000L
        const val YOUTUBE_START_MS = 100L
        const val YOUTUBE_MAX_MS = 15_000L
        const val READY_CHECK_MS = 400L
        const val MAX_WARM_UP_WAITS = 12
        const val QUIET_AFTER_SWITCH_MS = 10_000L
        val WARM_UP_ORDER = listOf(Platform.YOUTUBE, Platform.FACEBOOK, Platform.INSTAGRAM, Platform.TIKTOK)
        const val HTTP_CACHE_BYTES = 256L * 1024 * 1024
        const val BACK_EXIT_MS = 2_000L
        const val BACK_ANSWER_MS = 500L
        const val FALLBACK_CHROME = "159.0.0.0"
    }
}

/** Memicu [onHold] bila sentuhan ditahan selama [durationMs]; sentuhan singkat tetap menjadi klik. */
private class HoldListener(
    private val durationMs: Long,
    private val isEnabled: () -> Boolean,
    private val onHold: () -> Unit,
) : View.OnTouchListener {

    private var fired = false
    private val trigger = Runnable {
        fired = true
        onHold()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fired = false
                view.removeCallbacks(trigger)
                if (isEnabled()) view.postDelayed(trigger, durationMs)
            }
            MotionEvent.ACTION_MOVE -> {
                val inside = event.x >= 0 && event.y >= 0 && event.x < view.width && event.y < view.height
                if (!inside) view.removeCallbacks(trigger)
            }
            MotionEvent.ACTION_UP -> {
                view.removeCallbacks(trigger)
                if (fired) {
                    view.isPressed = false
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> view.removeCallbacks(trigger)
        }
        return false
    }
}
