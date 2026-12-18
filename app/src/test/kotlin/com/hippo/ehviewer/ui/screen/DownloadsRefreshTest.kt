package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.model.DownloadEntity
import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.database.model.GalleryEntity
import com.hippo.ehviewer.download.DownloadsFilterMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * BUG-267-01：下载页删空后必须从旧 totalCount 的 FilterMiss 回到 NoDownloads。
 *
 * 监听 DownloadManager.notifyFlow 后靠签名判断「成员/标签/状态有没有变」，再刷新列表与计数；
 * 这里锁签名的判定口径与空态最终结果。
 */
class DownloadsRefreshTest {

    private fun info(gid: Long, label: String? = null, state: Int = DownloadInfo.STATE_NONE) = DownloadInfo(
        galleryInfo = GalleryEntity(
            gid = gid,
            token = "",
            title = "测试$gid",
            titleJpn = null,
            thumbKey = null,
            category = 0,
            posted = null,
            uploader = null,
            rating = 0f,
            simpleTags = null,
            pages = 1,
            simpleLanguage = null,
            favoriteSlot = 0,
        ),
        dirname = null,
        downloadInfo = DownloadEntity(gid = gid, site = "eh", label = label),
    ).also { it.state = state }

    @Test
    fun `删除一条下载后签名变化，删空后计数回到 0`() {
        val first = info(1, "A")
        val second = info(2, null)
        val before = downloadSignatureOf(listOf(first, second))
        val after = downloadSignatureOf(listOf(first))
        assertNotEquals("删掉一条必须触发刷新", before, after)
        assertEquals(1, after.size)

        val counts = downloadCounts(listOf(first))
        assertEquals(1, counts.total)
        assertEquals(0, downloadCounts(emptyList<DownloadInfo>()).total)

        val filter = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "")
        // 删除前（或快照没刷新时）：有 1 本但可见 0 条会被判成筛选无结果
        assertEquals(DownloadsEmptyKind.FilterMiss, filter.emptyKind(libraryTotal = 1, keywordMatchCount = 1, visibleCount = 0))
        // 刷新后全库 0 本：必须回到「还没有下载」，且搜索词还在也优先报全空
        assertEquals(DownloadsEmptyKind.NoDownloads, filter.emptyKind(libraryTotal = 0, keywordMatchCount = 0, visibleCount = 0))
        assertEquals(
            DownloadsEmptyKind.NoDownloads,
            filter.copy(keyword = "不存在").emptyKind(libraryTotal = 0, keywordMatchCount = 0, visibleCount = 0),
        )
    }

    @Test
    fun `改标签或改状态会触发刷新，单纯下载进度变化不会`() {
        val one = info(1, "A", DownloadInfo.STATE_DOWNLOAD)
        val base = downloadSignatureOf(listOf(one))

        val downloaded = one.downloaded
        one.downloaded = downloaded + 1
        one.speed = 1024
        assertEquals("进度/速度变化不算列表结构变化", base, downloadSignatureOf(listOf(one)))

        one.label = "B"
        val relabeled = downloadSignatureOf(listOf(one))
        assertNotEquals("改标签后计数与筛选要刷新", base, relabeled)

        one.state = DownloadInfo.STATE_FINISH
        assertNotEquals("状态变化后按状态筛选的可见列表要刷新", relabeled, downloadSignatureOf(listOf(one)))
    }

    @Test
    fun `新增下载会改变签名`() {
        val one = info(1)
        assertNotEquals(
            downloadSignatureOf(listOf(one)),
            downloadSignatureOf(listOf(one, info(2))),
        )
    }
}
