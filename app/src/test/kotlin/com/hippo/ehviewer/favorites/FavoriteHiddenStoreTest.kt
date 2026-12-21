package com.hippo.ehviewer.favorites

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FavoriteHiddenStoreTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("hw-favorite-hidden").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun markPersistsAcrossInstancesAndClearRemoves() = runBlocking {
        val file = File(dir, "hidden.tsv")
        val first = FavoriteHiddenStore(file)

        assertEquals(MarkerChange.CHANGED, first.markHidden("eh", 11L))
        assertEquals(MarkerChange.UNCHANGED, first.markHidden("eh", 11L))
        assertEquals(MarkerChange.CHANGED, first.markHidden("nhentai", 22L))
        assertEquals(setOf(FavoriteKey("eh", 11L), FavoriteKey("nhentai", 22L)), first.snapshot())

        val restarted = FavoriteHiddenStore(file)
        assertTrue(restarted.isHidden("eh", 11L))
        assertTrue(restarted.isHidden("nhentai", 22L))
        assertFalse(restarted.isHidden("jm", 33L))
        assertTrue(file.readText().startsWith("#HW-FAVORITE-HIDDEN\t1\n"))
        assertTrue(file.readText().contains("eh\t11\n"))

        assertEquals(MarkerChange.CHANGED, restarted.clearHidden("eh", 11L))
        assertEquals(MarkerChange.UNCHANGED, restarted.clearHidden("eh", 11L))
        val afterClear = FavoriteHiddenStore(file)
        assertFalse(afterClear.isHidden("eh", 11L))
        assertTrue(afterClear.isHidden("nhentai", 22L))
    }

    @Test
    fun corruptFileIsQuarantinedLoggedAndDoesNotTouchSiblingFiles() = runBlocking {
        val file = File(dir, "hidden.tsv")
        val sibling = File(dir, "other-favorites-data.txt").apply { writeText("do-not-touch") }
        val corrupted = "broken-hidden-file\n"
        file.writeText(corrupted)
        val logs = mutableListOf<String>()

        val store = FavoriteHiddenStore(
            file = file,
            now = { 1234L },
            log = { message, _ -> logs += message },
        )

        assertFalse(store.isHidden("eh", 1L))
        assertFalse("损坏文件应被隔离而不是留在原地", file.exists())
        val backup = File(dir, "hidden.tsv.corrupt-1234")
        assertTrue("应保留损坏现场", backup.isFile)
        assertEquals(corrupted, backup.readText())
        assertEquals("do-not-touch", sibling.readText())
        assertTrue(logs.any { it.contains("损坏") && it.contains(backup.name) })

        assertEquals(MarkerChange.CHANGED, store.markHidden("eh", 7L))
        val restarted = FavoriteHiddenStore(file)
        assertTrue(restarted.isHidden("eh", 7L))
        assertEquals(corrupted, backup.readText())
    }

    @Test
    fun malformedLineIsTreatedAsCorruption() = runBlocking {
        val file = File(dir, "hidden.tsv")
        file.writeText("#HW-FAVORITE-HIDDEN\t1\neh\tnot-a-gid\n")
        val store = FavoriteHiddenStore(file, now = { 5L }, log = { _, _ -> })

        assertTrue(store.snapshot().isEmpty())
        assertTrue(File(dir, "hidden.tsv.corrupt-5").isFile)
    }

    @Test
    fun writeFailureKeepsFileAndMemoryUnchanged() = runBlocking {
        val file = File(dir, "hidden.tsv")
        val first = FavoriteHiddenStore(file)
        assertEquals(MarkerChange.CHANGED, first.markHidden("eh", 1L))

        val failing = FavoriteHiddenStore(
            file = file,
            writeText = { _, _ -> false },
            log = { _, _ -> },
        )
        assertTrue("读取旧文件不受写失败影响", failing.isHidden("eh", 1L))
        assertFalse(failing.isHidden("nhentai", 2L))

        assertEquals(MarkerChange.FAILED, failing.markHidden("nhentai", 2L))
        assertFalse(failing.isHidden("nhentai", 2L))
        assertEquals(MarkerChange.FAILED, failing.clearHidden("eh", 1L))
        assertTrue("清标记写失败时内存仍保持旧值", failing.isHidden("eh", 1L))

        val restarted = FavoriteHiddenStore(file)
        assertTrue(restarted.isHidden("eh", 1L))
        assertFalse(restarted.isHidden("nhentai", 2L))
    }

    @Test
    fun invalidKeysAreRejectedWithoutCreatingFile() = runBlocking {
        val file = File(dir, "hidden.tsv")
        val store = FavoriteHiddenStore(file, log = { _, _ -> })

        assertEquals(MarkerChange.FAILED, store.markHidden("bad\tsite", 1L))
        assertEquals(MarkerChange.FAILED, store.markHidden("eh", -1L))
        assertEquals(MarkerChange.FAILED, store.markHidden("   ", 1L))
        assertFalse(file.exists())
        assertTrue(store.snapshot().isEmpty())
    }

    @Test
    fun concurrentMarksPersistEveryKey() = runBlocking {
        val file = File(dir, "hidden.tsv")
        val store = FavoriteHiddenStore(file)

        coroutineScope {
            (1..40).map { gid ->
                launch(Dispatchers.Default) {
                    assertEquals(MarkerChange.CHANGED, store.markHidden("nhentai", gid.toLong()))
                }
            }.joinAll()
        }

        assertEquals(40, store.snapshot().size)
        val restarted = FavoriteHiddenStore(file)
        assertEquals((1L..40L).map { FavoriteKey("nhentai", it) }.toSet(), restarted.snapshot())
        assertFalse(File(dir, "hidden.tsv.tmp").exists())
    }

    @Test
    fun explicitFavoriteClearHelperRemovesMarkerAndReportsFailure() = runBlocking {
        val file = File(dir, "hidden.tsv")
        val store = FavoriteHiddenStore(file)
        FavoriteHiddenMarks.useStoreForTest(store)
        try {
            assertEquals(MarkerChange.CHANGED, store.markHidden("eh", 9L))
            assertEquals(MarkerChange.CHANGED, FavoriteHiddenMarks.clearForExplicitFavorite("eh", 9L))
            assertFalse(store.isHidden("eh", 9L))
            assertEquals(MarkerChange.UNCHANGED, FavoriteHiddenMarks.clearForExplicitFavorite("eh", 9L))

            assertEquals(MarkerChange.CHANGED, store.markHidden("jm", 10L))
            FavoriteHiddenMarks.useStoreForTest(
                FavoriteHiddenStore(file, writeText = { _, _ -> false }, log = { _, _ -> }),
            )
            assertEquals(MarkerChange.FAILED, FavoriteHiddenMarks.clearForExplicitFavorite("jm", 10L))
            assertTrue(FavoriteHiddenStore(file).isHidden("jm", 10L))
        } finally {
            FavoriteHiddenMarks.useStoreForTest(null)
        }
    }
}
