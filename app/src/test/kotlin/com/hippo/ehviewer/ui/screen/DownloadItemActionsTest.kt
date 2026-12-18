package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.database.model.GalleryEntity
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** #27/#26 下载页纯逻辑：可执行动作、删除范围、全选口径、搜索词归一与大小估算。 */
class DownloadItemActionsTest {

    private fun download(gid: Long, state: Int, pages: Int = 20): DownloadInfo {
        val gallery = GalleryEntity(gid, "test-$gid", "本 $gid", null, null, 1, null, null, 4.5f, null, pages, null, -1)
        return DownloadInfo(gallery, "$gid-seed").apply { this.state = state }
    }

    @Test
    fun `菜单动作随状态与章节能力增删`() {
        val finished = download(1, DownloadInfo.STATE_FINISH)
        assertEquals(
            listOf(
                DownloadItemAction.ViewDetail,
                DownloadItemAction.ContinueReading,
                DownloadItemAction.Redownload,
                DownloadItemAction.ExportCbz,
                DownloadItemAction.MoveLabel,
                DownloadItemAction.Delete,
            ),
            downloadItemActions(finished, hasChapters = false),
        )
        assertEquals(
            listOf(
                DownloadItemAction.ViewDetail,
                DownloadItemAction.ContinueReading,
                DownloadItemAction.Chapters,
                DownloadItemAction.Redownload,
                DownloadItemAction.ExportCbz,
                DownloadItemAction.MoveLabel,
                DownloadItemAction.Delete,
            ),
            downloadItemActions(finished, hasChapters = true),
        )

        val running = download(2, DownloadInfo.STATE_DOWNLOAD)
        assertEquals(
            listOf(
                DownloadItemAction.ViewDetail,
                DownloadItemAction.Chapters,
                DownloadItemAction.MoveLabel,
                DownloadItemAction.Delete,
            ),
            downloadItemActions(running, hasChapters = true),
        )
        val waiting = download(3, DownloadInfo.STATE_WAIT)
        assertEquals(
            listOf(DownloadItemAction.ViewDetail, DownloadItemAction.MoveLabel, DownloadItemAction.Delete),
            downloadItemActions(waiting, hasChapters = false),
        )
        val paused = download(4, DownloadInfo.STATE_NONE)
        assertEquals(
            listOf(
                DownloadItemAction.ViewDetail,
                DownloadItemAction.Redownload,
                DownloadItemAction.MoveLabel,
                DownloadItemAction.Delete,
            ),
            downloadItemActions(paused, hasChapters = false),
        )
        val failed = download(5, DownloadInfo.STATE_FAILED)
        assertEquals(
            listOf(
                DownloadItemAction.ViewDetail,
                DownloadItemAction.Redownload,
                DownloadItemAction.MoveLabel,
                DownloadItemAction.Delete,
            ),
            downloadItemActions(failed, hasChapters = false),
        )
    }

    @Test
    fun `开始只作用于未开始暂停与失败，暂停只作用于下载中与等待中`() {
        val list = listOf(
            download(1, DownloadInfo.STATE_NONE),
            download(2, DownloadInfo.STATE_WAIT),
            download(3, DownloadInfo.STATE_DOWNLOAD),
            download(4, DownloadInfo.STATE_FINISH),
            download(5, DownloadInfo.STATE_FAILED),
        )
        assertEquals(listOf(1L, 5L), startableDownloads(list).map { it.gid })
        assertEquals(listOf(2L, 3L), pausableDownloads(list).map { it.gid })
        assertTrue(hasActiveDownloads(list))
        assertFalse(hasActiveDownloads(list.filter { it.state != DownloadInfo.STATE_WAIT && it.state != DownloadInfo.STATE_DOWNLOAD }))
        assertFalse(hasActiveDownloads(emptyList()))
    }

    @Test
    fun `全选口径只看当前可见列表且空列表不算全选`() {
        fun selection(vararg keys: String) = DownloadSelectionState(keys.toSet())
        assertFalse(allVisibleSelected(emptyList(), selection()))
        assertFalse(allVisibleSelected(listOf("eh:1", "eh:2"), selection("eh:1")))
        assertTrue(allVisibleSelected(listOf("eh:1", "eh:2"), selection("eh:1", "eh:2")))
        // 另一个站同号不在可见列表里，不算全选
        assertFalse(allVisibleSelected(listOf("eh:1"), selection("hitomi:1")))
    }

    @Test
    fun `搜索框收起时空白输入清空搜索词，非空按空白归一`() {
        assertEquals("", normalizeSearchKeyword(""))
        assertEquals("", normalizeSearchKeyword("   "))
        assertEquals("Shiriana", normalizeSearchKeyword("  Shiriana "))
        assertEquals("foo bar", normalizeSearchKeyword("foo   bar"))
    }

    @Test
    fun `目录大小按实际文件估算，未知和空目录返回 0`() {
        assertNull(estimateReleaseBytes(emptyList()))
        assertEquals(0L, directoryBytes(null))
        assertEquals(0L, directoryBytes(File("definitely-not-a-real-path-xyz")))

        val root = Files.createTempDirectory("hw-download-size").toFile()
        try {
            assertEquals(0L, directoryBytes(root))
            File(root, "a.bin").writeBytes(ByteArray(100))
            File(root, "sub").mkdirs()
            File(root, "sub/b.bin").writeBytes(ByteArray(250))
            assertEquals(350L, directoryBytes(root))
            val single = File(root, "a.bin")
            assertEquals(100L, directoryBytes(single))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `预计释放只在勾选删除本地文件且有占用时显示`() {
        assertFalse(showReleaseEstimate(deleteFiles = false, releaseBytes = 1024L))
        assertFalse(showReleaseEstimate(deleteFiles = true, releaseBytes = null))
        assertFalse(showReleaseEstimate(deleteFiles = true, releaseBytes = 0L))
        assertTrue(showReleaseEstimate(deleteFiles = true, releaseBytes = 1024L))
    }
}
