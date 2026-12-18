package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.database.model.GalleryEntity
import com.hippo.ehviewer.download.DownloadsFilterMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** #24 下载状态筛选条：状态归类、计数口径与叠加筛选。 */
class DownloadStatusFilterTest {

    private fun download(
        gid: Long,
        state: Int,
        label: String? = null,
        title: String = "本 $gid",
    ): DownloadInfo {
        val gallery = GalleryEntity(gid, "test-$gid", title, null, null, 1, null, null, 4.5f, null, 20, null, -1)
        return DownloadInfo(gallery, "$gid-seed").apply {
            this.label = label
            this.state = state
        }
    }

    private val books = listOf(
        download(1, DownloadInfo.STATE_NONE, label = "A", title = "目标 暂停"),
        download(2, DownloadInfo.STATE_WAIT, label = "A", title = "目标 等待"),
        download(3, DownloadInfo.STATE_DOWNLOAD, label = "A", title = "目标 下载"),
        download(4, DownloadInfo.STATE_FINISH, label = "A", title = "目标 完成"),
        download(5, DownloadInfo.STATE_FAILED, label = "B", title = "别的 失败"),
        download(6, DownloadInfo.STATE_FINISH, label = "B", title = "别的 完成"),
    )

    @Test
    fun `六种状态归类与计数对应`() {
        val counts = downloadStatusCounts(books)
        assertEquals(6, counts.all)
        assertEquals(1, counts.count(DownloadStatusFilter.DOWNLOADING))
        assertEquals(1, counts.count(DownloadStatusFilter.WAITING))
        assertEquals(1, counts.count(DownloadStatusFilter.PAUSED))
        assertEquals(1, counts.count(DownloadStatusFilter.FAILED))
        assertEquals(2, counts.count(DownloadStatusFilter.FINISHED))

        DownloadStatusFilter.entries.forEach { status ->
            val visible = books.filter { status.matches(it) }
            assertEquals("${status.name} 计数应与选中后列表条数一致", counts.count(status), visible.size)
        }
    }

    @Test
    fun `归档中仍算下载中`() {
        val archiving = download(7, DownloadInfo.STATE_DOWNLOAD).apply { archiving = true }
        val counts = downloadStatusCounts(listOf(archiving))
        assertEquals(1, counts.count(DownloadStatusFilter.DOWNLOADING))
        assertEquals(0, counts.count(DownloadStatusFilter.FINISHED))
    }

    @Test
    fun `计数在搜索词与标签之后、状态筛选之前`() {
        val base = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "A", keyword = "目标")
        val baseList = books.filter { base.matchesBase(it) }
        val counts = downloadStatusCounts(baseList)
        assertEquals(4, counts.all)
        assertEquals(1, counts.count(DownloadStatusFilter.PAUSED))
        assertEquals(1, counts.count(DownloadStatusFilter.WAITING))
        assertEquals(1, counts.count(DownloadStatusFilter.DOWNLOADING))
        assertEquals(1, counts.count(DownloadStatusFilter.FINISHED))
        assertEquals(0, counts.count(DownloadStatusFilter.FAILED))

        // 切状态只收窄结果，不改计数
        val finished = base.copy(status = DownloadStatusFilter.FINISHED)
        val visible = books.filter { finished.take(it) }
        assertEquals(1, visible.size)
        assertEquals(counts, downloadStatusCounts(baseList))
        assertEquals(4, counts.all)
    }

    @Test
    fun `搜索词按全库匹配，标签与状态可叠加`() {
        val keywordOnly = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", keyword = "目标")
        assertEquals(4, books.count { keywordOnly.matchesKeyword(it) })

        val withLabel = keywordOnly.copy(label = "B")
        assertTrue(books.none { withLabel.matchesBase(it) })

        val combined = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "A", DownloadStatusFilter.FINISHED, "目标")
        assertEquals(listOf(4L), books.filter { combined.take(it) }.map { it.gid })
    }

    @Test
    fun `筛选激活判定包含状态`() {
        assertFalse(DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", DownloadStatusFilter.ALL).hasActiveFilter)
        assertTrue(DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", DownloadStatusFilter.FAILED).hasActiveFilter)
    }

    @Test
    fun `搜索不匹配时全库关键词匹配数为零`() {
        val keyword = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", keyword = "不存在")
        assertEquals(0, books.count { keyword.matchesKeyword(it) })
    }
}
