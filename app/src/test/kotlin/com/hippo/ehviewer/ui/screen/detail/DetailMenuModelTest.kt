package com.hippo.ehviewer.ui.screen.detail

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.i18n.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 详情页公共组件里的纯逻辑：菜单项顺序/可见性、下载五态映射、链接格式。 */
class DetailMenuModelTest {

    @Test
    fun menuKeysKeepOrderAndHideUnavailableEntries() {
        assertEquals(
            listOf(
                DetailMenuKey.COPY_TITLE,
                DetailMenuKey.COPY_ID,
                DetailMenuKey.COPY_LINK,
                DetailMenuKey.SHARE,
                DetailMenuKey.SEARCH_TITLE,
            ),
            buildDetailMenuKeys(hasCopyId = true, hasLink = true, hasTitle = true),
        )
        assertEquals(
            listOf(DetailMenuKey.COPY_TITLE, DetailMenuKey.COPY_ID, DetailMenuKey.SHARE, DetailMenuKey.SEARCH_TITLE),
            buildDetailMenuKeys(hasCopyId = true, hasLink = false, hasTitle = true),
        )
        assertEquals(
            listOf(DetailMenuKey.COPY_TITLE, DetailMenuKey.COPY_LINK, DetailMenuKey.SHARE, DetailMenuKey.SEARCH_TITLE),
            buildDetailMenuKeys(hasCopyId = false, hasLink = true, hasTitle = true),
        )
        assertEquals(
            listOf(DetailMenuKey.SHARE),
            buildDetailMenuKeys(hasCopyId = false, hasLink = false, hasTitle = false),
        )
    }

    @Test
    fun extraAlwaysComesLast() {
        val keys = buildDetailMenuKeys(
            hasCopyId = true,
            hasLink = true,
            hasTitle = true,
            hasExtra = true,
        )
        assertEquals(DetailMenuKey.EXTRA, keys.last())
        assertEquals(1, keys.count { it == DetailMenuKey.EXTRA })

        val noTitle = buildDetailMenuKeys(hasCopyId = false, hasLink = false, hasTitle = false, hasExtra = true)
        assertEquals(listOf(DetailMenuKey.SHARE, DetailMenuKey.EXTRA), noTitle)
    }

    @Test
    fun downloadUiMapsAllFiveStates() {
        val invalid = detailDownloadUi(DownloadInfo.STATE_INVALID)
        assertEquals(R.string.download, invalid.labelRes)
        assertTrue(invalid.enabled)
        assertFalse(invalid.loading)

        val paused = detailDownloadUi(DownloadInfo.STATE_NONE)
        assertEquals(R.string.download_state_paused, paused.labelRes)
        assertTrue(paused.enabled)
        assertFalse(paused.loading)

        for (state in listOf(DownloadInfo.STATE_WAIT, DownloadInfo.STATE_DOWNLOAD)) {
            val downloading = detailDownloadUi(state)
            assertEquals(R.string.download_state_downloading, downloading.labelRes)
            assertFalse(downloading.enabled)
            assertTrue(downloading.loading)
        }
        val archiving = detailDownloadUi(DownloadInfo.STATE_DOWNLOAD, archiving = true)
        assertEquals(R.string.download_state_archiving, archiving.labelRes)
        assertFalse(archiving.enabled)
        assertTrue(archiving.loading)

        val finish = detailDownloadUi(DownloadInfo.STATE_FINISH)
        assertEquals(R.string.download_state_downloaded, finish.labelRes)
        assertFalse(finish.enabled)
        assertFalse(finish.loading)

        val failed = detailDownloadUi(DownloadInfo.STATE_FAILED)
        assertEquals(R.string.action_retry, failed.labelRes)
        assertTrue(failed.enabled)
        assertFalse(failed.loading)

        val unknown = detailDownloadUi(999)
        assertEquals(R.string.download, unknown.labelRes)
        assertTrue(unknown.enabled)
    }

    @Test
    fun canonicalLinksFollowCapabilityTable() {
        assertEquals("https://nhentai.net/g/123456/", DetailLinks.nhentaiGalleryUrl(123456))
        assertEquals("https://hitomi.la/galleries/3213319.html", DetailLinks.hitomiGalleryUrl("3213319"))
        assertEquals("https://www.wnacg.com/photos-index-aid-2713061.html", DetailLinks.htmangaGalleryUrl("2713061"))
    }

    @Test
    fun longPicacgIdIsAbbreviatedForDisplayOnly() {
        assertEquals("5f0a1c…9b2d", abbreviateDetailId("5f0a1c99d4e7a2b3c4d5e6f79b2d"))
        assertEquals("5f0a1c", abbreviateDetailId("5f0a1c"))
        assertEquals("123456789012", abbreviateDetailId("123456789012"))
    }

    @Test
    fun authorPrefixUsesLocaleAwareColon() {
        assertEquals("作者：", detailAuthorLabel("作者", fullWidthColon = true))
        assertEquals("Author: ", detailAuthorLabel("Author", fullWidthColon = false))
        assertTrue(detailAuthorUsesFullWidthColon("zh"))
        assertTrue(detailAuthorUsesFullWidthColon("ja"))
        assertFalse(detailAuthorUsesFullWidthColon("en"))
        assertFalse(detailAuthorUsesFullWidthColon("ko"))
    }
}
