// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.ui

import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

val Configuration.isNight: Boolean
    get() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** Bilah sistem transparan di atas latar aplikasi, dengan warna ikon sesuai tema yang sedang dipakai. */
fun ComponentActivity.applySystemBars() {
    // Dibaca ulang setiap kali: androidx memanggil lambda pertama lagi saat tema berganti tanpa membuat ulang Activity.
    val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { it.configuration.isNight }
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
}
