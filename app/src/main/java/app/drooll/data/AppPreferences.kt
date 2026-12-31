// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.data

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import app.drooll.engine.WatchDay

enum class ThemeMode(val nightMode: Int) {
    SYSTEM(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
    LIGHT(AppCompatDelegate.MODE_NIGHT_NO),
    DARK(AppCompatDelegate.MODE_NIGHT_YES),
}

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ID("id"),
    EN("en"),
    ;

    val locales: LocaleListCompat get() = LocaleListCompat.forLanguageTags(tag)

    companion object {
        /** Android 13+ punya halaman bahasa per aplikasi sendiri, jadi nilai sistem yang menjadi acuan. */
        fun of(locales: LocaleListCompat): AppLanguage = when (locales[0]?.language) {
            "in", "id" -> ID // Java lama menulis bahasa Indonesia sebagai "in".
            "en" -> EN
            else -> SYSTEM
        }
    }
}

/** Semua pengaturan yang memengaruhi satu WebView; dibandingkan untuk tahu apa yang perlu dimuat ulang. */
data class FeedSettings(
    val region: FeedRegion,
    val allowProfile: Boolean,
    val autoUnmute: Boolean,
    /** Bertambah setiap kali sesi platform ini dihapus. */
    val sessionResets: Int,
)

class AppPreferences(private val context: Context) {

    private val store: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var themeMode: ThemeMode
        get() = enum("themeMode", ThemeMode.DARK)
        set(value) = store.edit { putString("themeMode", value.name) }

    var appLanguage: AppLanguage
        get() = enum("appLanguage", AppLanguage.SYSTEM)
        set(value) = store.edit { putString("appLanguage", value.name) }

    var feedRegion: FeedRegion
        get() = enum("feedRegion", FeedRegion.DEFAULT)
        set(value) = store.edit { putString("feedRegion", value.name) }

    var autoUnmute: Boolean
        get() = store.getBoolean("autoUnmute", true)
        set(value) = store.edit { putBoolean("autoUnmute", value) }

    var settingsButtonSubtle: Boolean
        get() = store.getBoolean("settingsButtonSubtle", true)
        set(value) = store.edit { putBoolean("settingsButtonSubtle", value) }

    /** Hemat RAM: hanya [MAX_LIVE_TABS] tab yang tetap di memori. Bawaannya menyala hanya di HP ber-RAM kecil. */
    var memorySaver: Boolean
        get() = store.getBoolean("memorySaver", hasLittleRam)
        set(value) = store.edit { putBoolean("memorySaver", value) }

    private val hasLittleRam by lazy {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        memory.totalMem < ROOMY_RAM_BYTES
    }

    /** Catatan waktu tonton hari terakhir aplikasi dipakai; null bila belum pernah. */
    var watchDay: WatchDay?
        get() = store.getLong("watchDay", -1L).takeIf { it >= 0L }
            ?.let { WatchDay(it, store.getLong("watchMillis", 0L), store.getBoolean("watchGoalShown", false)) }
        set(value) = store.edit {
            putLong("watchDay", value?.epochDay ?: -1L)
            putLong("watchMillis", value?.millis ?: 0L)
            putBoolean("watchGoalShown", value?.goalShown == true)
        }

    fun allowProfile(platform: Platform): Boolean = store.getBoolean(profileKey(platform), false)

    fun setAllowProfile(platform: Platform, allowed: Boolean) =
        store.edit { putBoolean(profileKey(platform), allowed) }

    fun markSessionReset(platform: Platform) =
        store.edit { putInt(resetKey(platform), sessionResets(platform) + 1) }

    fun feedSettings(platform: Platform) =
        FeedSettings(feedRegion, allowProfile(platform), autoUnmute, sessionResets(platform))

    private fun sessionResets(platform: Platform) = store.getInt(resetKey(platform), 0)

    private fun profileKey(platform: Platform) = when (platform) {
        Platform.TIKTOK -> "allowProfileTikTok"
        Platform.INSTAGRAM -> "allowProfileInstagram"
        Platform.YOUTUBE -> "allowProfileYouTube"
        Platform.FACEBOOK -> "allowProfileFacebook"
    }

    private fun resetKey(platform: Platform) = "sessionResets.${platform.name}"

    companion object {
        const val MAX_LIVE_TABS = 2

        /** HP "6 GB" melaporkan sedikit di bawahnya, karena sebagian RAM dipakai sistem. */
        private const val ROOMY_RAM_BYTES = 5_000_000_000L
    }

    /** Nilai yang tidak dikenal (mis. dari versi lain) kembali ke [default]. */
    private inline fun <reified T : Enum<T>> enum(key: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == store.getString(key, null) } ?: default
}
