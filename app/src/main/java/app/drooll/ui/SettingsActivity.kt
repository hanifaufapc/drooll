// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.ui

import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Switch
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import app.drooll.BuildConfig
import app.drooll.DroollApp
import app.drooll.R
import app.drooll.data.AppLanguage
import app.drooll.data.AppPreferences
import app.drooll.data.FeedRegion
import app.drooll.data.Platform
import app.drooll.data.ThemeMode
import app.drooll.databinding.ActivitySettingsBinding
import app.drooll.databinding.RowActionBinding
import app.drooll.databinding.RowSwitchBinding
import app.drooll.engine.SessionCleaner
import app.drooll.engine.WatchTimer

/** Perubahan disimpan langsung; MainActivity menerapkannya ke WebView saat kembali tampil. */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: AppPreferences
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBars()
        prefs = AppPreferences(this)
        // Bahasa bisa juga diganti dari pengaturan Android, jadi samakan dulu.
        prefs.appLanguage = AppLanguage.of(AppCompatDelegate.getApplicationLocales())
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets()

        binding.back.setOnClickListener { finish() }
        bindAppearance()
        bindProfiles()
        bindMedia()
        bindPerformance()
        bindWatchTime()
        bindResets()
        binding.about.text = getString(R.string.about, BuildConfig.VERSION_NAME)
    }

    override fun onDestroy() {
        dialog?.dismiss() // Activity ini dibuat ulang saat layar diputar, dan dialog yang tertinggal menahannya di memori.
        super.onDestroy()
    }

    private fun bindAppearance() {
        bindChoice(binding.theme, R.string.theme, named(THEMES), { prefs.themeMode }) {
            prefs.themeMode = it
            AppCompatDelegate.setDefaultNightMode(it.nightMode)
        }
        bindChoice(binding.language, R.string.language, named(LANGUAGES), { prefs.appLanguage }) {
            prefs.appLanguage = it
            AppCompatDelegate.setApplicationLocales(it.locales)
        }
        bindChoice(binding.region, R.string.region, named(REGIONS), { prefs.feedRegion }) { prefs.feedRegion = it }
    }

    private fun bindProfiles() {
        for (platform in Platform.entries) {
            val row = when (platform) {
                Platform.TIKTOK -> binding.profileTiktok
                Platform.INSTAGRAM -> binding.profileInstagram
                Platform.YOUTUBE -> binding.profileYoutube
                Platform.FACEBOOK -> binding.profileFacebook
            }
            val title = getString(R.string.allow_profile, getString(platform.label))
            bindSwitch(row, title, null, prefs.allowProfile(platform)) { prefs.setAllowProfile(platform, it) }
        }
    }

    private fun bindMedia() {
        bindSwitch(
            binding.autoUnmute, getString(R.string.auto_unmute), getString(R.string.auto_unmute_note), prefs.autoUnmute,
        ) { prefs.autoUnmute = it }
        bindSwitch(
            binding.subtleButton, getString(R.string.subtle_button), getString(R.string.subtle_button_note),
            prefs.settingsButtonSubtle,
        ) { prefs.settingsButtonSubtle = it }
    }

    private fun bindPerformance() =
        bindChoice(binding.memorySaver, R.string.memory_saver, named(MEMORY), { prefs.memorySaver }) { prefs.memorySaver = it }

    private fun bindWatchTime() {
        val timer = (application as DroollApp).watchTimer
        val row = binding.watchToday

        // Hitungan berhenti selama halaman ini terbuka, jadi angkanya tidak perlu diperbarui berkala.
        fun show() {
            val minutes = (timer.today / WatchTimer.MINUTE_MS).toInt()
            val goal = WatchTimer.GOAL_HOURS * 60
            row.summary.text = getString(
                R.string.watch_progress, minutes / 60, minutes % 60, WatchTimer.GOAL_HOURS, minutes * 100 / goal,
            )
            row.bar.max = goal
            row.bar.progress = minutes
        }
        row.title.setText(R.string.watch_today)
        show()
        binding.watchReset.title.setText(R.string.watch_reset)
        binding.watchReset.root.setOnClickListener {
            confirm(getString(R.string.watch_reset_title), getString(R.string.watch_reset_message)) {
                timer.reset()
                show()
            }
        }
    }

    private fun bindResets() {
        for (platform in Platform.entries) {
            val row = when (platform) {
                Platform.TIKTOK -> binding.resetTiktok
                Platform.INSTAGRAM -> binding.resetInstagram
                Platform.YOUTUBE -> binding.resetYoutube
                Platform.FACEBOOK -> binding.resetFacebook
            }
            val name = getString(platform.label)
            val message = if (platform == Platform.YOUTUBE) R.string.reset_confirm_youtube else R.string.reset_confirm
            row.title.text = getString(R.string.reset_session, name)
            row.root.setOnClickListener {
                confirm(getString(R.string.reset_confirm_title, name), getString(message, name)) {
                    SessionCleaner.clear(applicationContext, platform) { showToast(getString(R.string.reset_done, name)) }
                    prefs.markSessionReset(platform)
                }
            }
        }
        binding.resetAll.title.setText(R.string.reset_all)
        binding.resetAll.title.setTextColor(getColor(R.color.danger))
        binding.resetAll.root.setOnClickListener {
            confirm(getString(R.string.reset_all_confirm_title), getString(R.string.reset_all_confirm)) {
                SessionCleaner.clearAll(applicationContext) { showToast(getString(R.string.reset_all_done)) }
                Platform.entries.forEach(prefs::markSessionReset)
            }
        }
    }

    private fun <T> named(options: List<Pair<T, Int>>) = options.map { (value, label) -> value to getString(label) }

    private fun <T> bindChoice(
        row: RowActionBinding,
        @StringRes title: Int,
        options: List<Pair<T, String>>,
        current: () -> T,
        onPick: (T) -> Unit,
    ) {
        fun showValue() {
            // Nilai tersimpan bisa berasal dari versi lain yang pilihannya berbeda.
            row.summary.text = options.firstOrNull { it.first == current() }?.second ?: current().toString()
            row.summary.isVisible = true
        }
        row.title.setText(title)
        showValue()
        row.root.setOnClickListener {
            val labels = options.map { it.second }.toTypedArray()
            val selected = options.indexOfFirst { it.first == current() }
            dialog = AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, selected) { dialog, index ->
                    dialog.dismiss()
                    if (index != selected) {
                        onPick(options[index].first)
                        showValue()
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun bindSwitch(
        row: RowSwitchBinding,
        title: String,
        summary: String?,
        initial: Boolean,
        onChange: (Boolean) -> Unit,
    ) {
        row.title.text = title
        row.summary.text = summary
        row.summary.isVisible = summary != null
        // Nilainya selalu dibaca dari preferensi, bukan dari state tampilan yang dipulihkan Android.
        row.toggle.isSaveEnabled = false
        row.toggle.isChecked = initial
        row.root.setOnClickListener {
            row.toggle.toggle()
            onChange(row.toggle.isChecked)
        }
        row.root.accessibilityDelegate = object : View.AccessibilityDelegate() {
            @Suppress("DEPRECATION") // Pengganti isChecked baru ada di API 36.
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Switch::class.java.name
                info.isCheckable = true
                info.isChecked = row.toggle.isChecked
            }
        }
    }

    private fun confirm(title: String, message: String, onConfirm: () -> Unit) {
        dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(R.string.reset_action) { _, _ -> onConfirm() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showToast(message: String) = Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.updatePadding(bars.left, bars.top, bars.right, 0)
            binding.scroll.updatePadding(bottom = bars.bottom) // Isi tetap bergulir di belakang navigation bar.
            WindowInsetsCompat.CONSUMED
        }
    }

    private companion object {
        val THEMES = listOf(
            ThemeMode.SYSTEM to R.string.follow_system,
            ThemeMode.LIGHT to R.string.theme_light,
            ThemeMode.DARK to R.string.theme_dark,
        )
        val LANGUAGES = listOf(
            AppLanguage.SYSTEM to R.string.follow_system,
            AppLanguage.ID to R.string.language_id,
            AppLanguage.EN to R.string.language_en,
        )
        val MEMORY = listOf(true to R.string.memory_saver_on, false to R.string.memory_saver_off)
        val REGIONS = listOf(
            FeedRegion.DEFAULT to R.string.region_default,
            FeedRegion.ID to R.string.region_id,
            FeedRegion.EN to R.string.region_en,
            FeedRegion.JP to R.string.region_jp,
            FeedRegion.KR to R.string.region_kr,
        )
    }
}
