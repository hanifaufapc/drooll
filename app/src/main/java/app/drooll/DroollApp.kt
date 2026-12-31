// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll

import android.app.Application
import android.os.SystemClock
import androidx.appcompat.app.AppCompatDelegate
import app.drooll.data.AppPreferences
import app.drooll.engine.WatchTimer
import java.time.LocalDateTime

class DroollApp : Application() {

    /** Dipakai bersama oleh MainActivity (menghitung) dan SettingsActivity (menampilkan dan mereset). */
    val watchTimer by lazy {
        val prefs = AppPreferences(this)
        WatchTimer(SystemClock::elapsedRealtime, LocalDateTime::now, { prefs.watchDay }, { prefs.watchDay = it })
    }

    override fun onCreate() {
        super.onCreate()
        // Sebelum Activity pertama dibuat, supaya tidak ada kilatan tema yang salah.
        // Bahasa tidak perlu dipasang di sini: AppCompat dan Android menyimpannya sendiri.
        AppCompatDelegate.setDefaultNightMode(AppPreferences(this).themeMode.nightMode)
    }
}
