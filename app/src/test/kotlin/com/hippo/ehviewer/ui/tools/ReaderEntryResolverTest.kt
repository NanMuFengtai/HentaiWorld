package com.hippo.ehviewer.ui.tools

import com.hippo.ehviewer.progress.ProgressStore
import com.hippo.ehviewer.ui.reader.ReaderScreenArgs
import org.junit.Assert.assertEquals
import org.junit.Test

/** navToReader 对哔咔/nhentai/禁漫的入口参数解析（纯逻辑）。 */
class ReaderEntryResolverTest {

    @Test
    fun `哔咔无进度时回退第一话第一页`() {
        val args = picacgReaderArgs(id = "24hex", page = -1, entry = null)
        assertEquals(ReaderScreenArgs.Picacg("24hex", chapter = "1", page = 0), args)
    }

    @Test
    fun `哔咔有进度时按记录的话和页续读`() {
        val entry = ProgressStore.Entry(page = 7, total = 20, chapter = "ch-3")
        val args = picacgReaderArgs(id = "24hex", page = -1, entry = entry)
        assertEquals(ReaderScreenArgs.Picacg("24hex", chapter = "ch-3", page = 7), args)
    }

    @Test
    fun `哔咔显式页只覆盖页，章节仍可用记录`() {
        val entry = ProgressStore.Entry(page = 7, total = 20, chapter = "ch-3")
        val explicit = picacgReaderArgs(id = "24hex", page = 2, entry = entry)
        assertEquals(ReaderScreenArgs.Picacg("24hex", chapter = "ch-3", page = 2), explicit)
        val noChapter = picacgReaderArgs(id = "24hex", page = 2, entry = ProgressStore.Entry(page = 7))
        assertEquals(ReaderScreenArgs.Picacg("24hex", chapter = "1", page = 2), noChapter)
    }

    @Test
    fun `nhentai 无进度从第一页起，有进度按记录续读`() {
        assertEquals(ReaderScreenArgs.Nhentai(42L, page = 0), nhentaiReaderArgs(42L, -1, null))
        val entry = ProgressStore.Entry(page = 5, total = 30)
        assertEquals(ReaderScreenArgs.Nhentai(42L, page = 5), nhentaiReaderArgs(42L, -1, entry))
        assertEquals(ReaderScreenArgs.Nhentai(42L, page = 1), nhentaiReaderArgs(42L, 1, entry))
    }

    @Test
    fun `禁漫无进度时回退默认章第一页`() {
        val args = jmReaderArgs(albumId = 1363528L, page = -1, entry = null)
        assertEquals(ReaderScreenArgs.Jm(1363528L, chapterId = 1363528L, page = 0), args)
    }

    @Test
    fun `禁漫有进度时按记录的章节和页续读`() {
        val entry = ProgressStore.Entry(page = 9, total = 24, chapter = "7654321")
        val args = jmReaderArgs(albumId = 1363528L, page = -1, entry = entry)
        assertEquals(ReaderScreenArgs.Jm(1363528L, chapterId = 7654321L, page = 9), args)
    }

    @Test
    fun `禁漫记录章节非法时退回默认章，显式页覆盖`() {
        val entry = ProgressStore.Entry(page = 9, chapter = "bad")
        val args = jmReaderArgs(albumId = 1363528L, page = 3, entry = entry)
        assertEquals(ReaderScreenArgs.Jm(1363528L, chapterId = 1363528L, page = 3), args)
    }
}
