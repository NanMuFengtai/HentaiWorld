package com.hippo.ehviewer.progress

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.database.model.GalleryEntity
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.picacg.PicacgId
import org.junit.Assert.assertEquals
import org.junit.Test

/** ① 重置已下载画廊进度：统一键换算（含哔咔完整 ObjectId 与 gidText 兜底）。 */
class ReadingProgressResetterTest {
    @Test
    fun numericSourcesUseGidString() {
        assertEquals(
            ReadingProgressTarget(SiteKey.EH, 123, "123"),
            readingProgressTargetOf(SiteKey.EH, 123, null),
        )
        assertEquals(
            ReadingProgressTarget(SiteKey.NHENTAI, 77, "77"),
            readingProgressTargetOf(SiteKey.NHENTAI, 77, null),
        )
        assertEquals(
            ReadingProgressTarget(SiteKey.JM, 55, "55"),
            readingProgressTargetOf(SiteKey.JM, 55, "ignored"),
        )
    }

    @Test
    fun picacgUsesFullHexIdOrPrefixFallback() {
        val id = "5f7a1b2c3d4e5f6a7b8c9d0e"
        val gid = PicacgId.toLongGid(id)
        assertEquals(
            ReadingProgressTarget(SiteKey.PICACG, gid, id),
            readingProgressTargetOf(SiteKey.PICACG, gid, id),
        )
        assertEquals(
            ReadingProgressTarget(SiteKey.PICACG, gid, PicacgId.prefixOf(gid)),
            readingProgressTargetOf(SiteKey.PICACG, gid, null),
        )
    }

    private fun download(
        site: String,
        gid: Long,
        downloadState: Int,
        gidText: String? = null,
    ): DownloadInfo {
        val gallery = GalleryEntity(
            gid = gid,
            token = "",
            title = "title-$gid",
            titleJpn = null,
            thumbKey = null,
            category = 0,
            posted = null,
            uploader = null,
            rating = 0f,
            simpleTags = null,
            pages = 0,
            simpleLanguage = null,
            favoriteSlot = 0,
            site = site,
            gidText = gidText,
        )
        return DownloadInfo(galleryInfo = gallery, dirname = null).also { it.state = downloadState }
    }

    @Test
    fun resetOnlyTakesFinishedDownloadsAndDeduplicates() {
        val picacgId = "5f7a1b2c3d4e5f6a7b8c9d0e"
        val picacgGid = PicacgId.toLongGid(picacgId)
        val infos = listOf(
            download(SiteKey.EH, 1, DownloadInfo.STATE_FINISH),
            download(SiteKey.EH, 2, DownloadInfo.STATE_WAIT),
            download(SiteKey.EH, 3, DownloadInfo.STATE_DOWNLOAD),
            download(SiteKey.EH, 4, DownloadInfo.STATE_FAILED),
            download(SiteKey.EH, 5, DownloadInfo.STATE_NONE),
            download(SiteKey.EH, 6, DownloadInfo.STATE_INVALID),
            download(SiteKey.HITOMI, 1, DownloadInfo.STATE_FINISH),
            download(SiteKey.PICACG, picacgGid, DownloadInfo.STATE_FINISH, gidText = picacgId),
            download(SiteKey.EH, 1, DownloadInfo.STATE_FINISH),
        )
        assertEquals(
            listOf(
                ReadingProgressTarget(SiteKey.EH, 1, "1"),
                ReadingProgressTarget(SiteKey.HITOMI, 1, "1"),
                ReadingProgressTarget(SiteKey.PICACG, picacgGid, picacgId),
            ),
            completedReadingProgressTargets(infos),
        )
    }
}
