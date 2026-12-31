// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

package app.drooll.data

import app.drooll.data.FeedRegion.DEFAULT
import app.drooll.data.FeedRegion.EN
import app.drooll.data.FeedRegion.ID
import app.drooll.data.FeedRegion.JP
import app.drooll.data.FeedRegion.KR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedRegionTest {

    private fun expect(platform: Platform, base: String, vararg queries: Pair<FeedRegion, String>) {
        assertEquals("semua region harus diuji", FeedRegion.entries.toSet(), queries.map { it.first }.toSet())
        for ((region, query) in queries) assertEquals("$platform $region", base + query, platform.feedUrl(region))
    }

    @Test
    fun tiktok() = expect(
        Platform.TIKTOK, "https://www.tiktok.com/foryou",
        DEFAULT to "", ID to "?lang=id-ID", EN to "?lang=en", JP to "?lang=ja-JP", KR to "?lang=ko-KR",
    )

    @Test
    fun instagram() = expect(
        Platform.INSTAGRAM, "https://www.instagram.com/reels/",
        DEFAULT to "", ID to "?hl=id", EN to "?hl=en", JP to "?hl=ja", KR to "?hl=ko",
    )

    @Test
    fun youtube() = expect(
        Platform.YOUTUBE, "https://m.youtube.com/shorts",
        DEFAULT to "", ID to "?hl=id&gl=ID", EN to "?hl=en&gl=US", JP to "?hl=ja&gl=JP", KR to "?hl=ko&gl=KR",
    )

    @Test
    fun facebook() = expect(
        Platform.FACEBOOK, "https://m.facebook.com/reel/",
        DEFAULT to "", ID to "?locale=id_ID", EN to "?locale=en_US", JP to "?locale=ja_JP", KR to "?locale=ko_KR",
    )

    @Test
    fun acceptLanguage() {
        assertNull(DEFAULT.acceptLanguage)
        assertEquals("id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7", ID.acceptLanguage)
        assertEquals("en-US,en;q=0.9", EN.acceptLanguage)
        assertEquals("ja-JP,ja;q=0.9,en-US;q=0.8,en;q=0.7", JP.acceptLanguage)
        assertEquals("ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7", KR.acceptLanguage)
    }
}
