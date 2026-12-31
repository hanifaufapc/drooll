// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.data

/**
 * Bahasa dan negara yang diminta ke situs. Hanya mengubah bahasa web dan parameter region; server
 * tetap memakai IP dan akun untuk memilih isi feed.
 *
 * @property tag tag bahasa BCP 47 (mis. ja-JP), atau null untuk mengikuti perangkat.
 */
enum class FeedRegion(val tag: String?) {
    DEFAULT(null),
    ID("id-ID"),
    EN("en-US"),
    JP("ja-JP"),
    KR("ko-KR"),
    ;

    val language: String get() = tag.orEmpty().substringBefore('-')
    val country: String get() = tag.orEmpty().substringAfter('-')

    /** Nilai header Accept-Language, atau null bila header bawaan WebView dibiarkan. */
    val acceptLanguage: String?
        get() = when {
            tag == null -> null
            language == "en" -> "$tag,en;q=0.9"
            else -> "$tag,$language;q=0.9,en-US;q=0.8,en;q=0.7"
        }
}
