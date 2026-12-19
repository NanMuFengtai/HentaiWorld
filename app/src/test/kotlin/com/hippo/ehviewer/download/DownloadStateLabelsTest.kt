package com.hippo.ehviewer.download

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.database.model.GalleryEntity
import com.ehviewer.core.database.model.downloadArchiveFailed
import com.hippo.ehviewer.ui.main.downloadPausedProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 下载失败 / 暂停两处文案判据的纯函数测试。 */
class DownloadStateLabelsTest {

    @Test
    fun `普通下载失败不显示为归档失败`() {
        assertFalse(downloadArchiveFailed(DownloadInfo.STATE_FAILED, archiveStepFailed = false))
        assertTrue(downloadArchiveFailed(DownloadInfo.STATE_FAILED, archiveStepFailed = true))
        assertFalse(downloadArchiveFailed(DownloadInfo.STATE_FINISH, archiveStepFailed = true))
        assertFalse(downloadArchiveFailed(DownloadInfo.STATE_NONE, archiveStepFailed = true))
    }

    @Test
    fun `归档失败标记与 legacy 拆开`() {
        val normal = downloadInfo(state = DownloadInfo.STATE_FAILED, legacy = 0, archiveStepFailed = false)
        val archived = downloadInfo(state = DownloadInfo.STATE_FAILED, legacy = 0, archiveStepFailed = true)
        assertFalse(normal.archiveFailed)
        assertTrue(archived.archiveFailed)
    }

    @Test
    fun `暂停收尾保留内存已下页数`() {
        assertEquals(18, pausedFinishedPages(current = 18, observed = 0))
        assertEquals(18, pausedFinishedPages(current = 0, observed = 18))
        assertEquals(18, pausedFinishedPages(current = 12, observed = 18))
        assertEquals(18, pausedFinishedPages(current = 18, observed = 12))
        assertEquals(0, pausedFinishedPages(current = 0, observed = 0))
    }

    @Test
    fun `暂停收尾用整本页数对齐多话本分母`() {
        assertEquals(20, pausedPageTotal(currentPages = 12, bookTotal = 20))
        assertEquals(20, pausedPageTotal(currentPages = 20, bookTotal = 20))
        assertEquals(20, pausedPageTotal(currentPages = 20, bookTotal = 0))
    }

    @Test
    fun `暂停后合并的已完成页数直接驱动卡片进度`() {
        val finished = pausedFinishedPages(current = 0, observed = 18)
        val paused = downloadPausedProgress(DownloadInfo.STATE_NONE, finished, pages = 24)
        assertEquals(18, paused?.finished)
        assertEquals(24, paused?.pages)
    }

    @Test
    fun `零页完成但页数已知时显示已暂停为零-y`() {
        val paused = downloadPausedProgress(DownloadInfo.STATE_NONE, finished = 0, pages = 24)
        assertEquals(0, paused?.finished)
        assertEquals(24, paused?.pages)
        assertTrue(downloadPausedProgress(DownloadInfo.STATE_NONE, finished = 0, pages = 0) == null)
    }

    private fun downloadInfo(state: Int, legacy: Int, archiveStepFailed: Boolean): DownloadInfo {
        val gallery = GalleryEntity(
            gid = 1,
            token = "",
            title = null,
            titleJpn = null,
            thumbKey = null,
            category = 0,
            posted = null,
            uploader = null,
            rating = 0f,
            simpleTags = null,
            pages = 24,
            simpleLanguage = null,
            favoriteSlot = 0,
        )
        return DownloadInfo(gallery, "gallery").apply {
            this.state = state
            this.legacy = legacy
            this.archiveStepFailed = archiveStepFailed
        }
    }
}
