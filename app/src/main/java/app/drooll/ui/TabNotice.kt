// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.drooll.R

/** Pesan yang menutupi halaman sebuah tab ketika feed-nya tidak bisa ditampilkan. */
enum class TabNotice(
    /** 0 = pakai ikon platform. */
    @param:DrawableRes val icon: Int,
    @param:StringRes val title: Int,
    @param:StringRes val message: Int,
    @param:StringRes val action: Int,
) {
    LOGIN_REQUIRED(0, R.string.notice_login_title, R.string.notice_login_message, R.string.notice_login_action),
    OFFLINE(R.drawable.ic_offline, R.string.notice_offline_title, R.string.notice_offline_message, R.string.reload),
    LOAD_FAILED(R.drawable.ic_warning, R.string.notice_failed_title, R.string.notice_failed_message, R.string.reload),
}
