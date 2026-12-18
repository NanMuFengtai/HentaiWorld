package com.hippo.ehviewer.htmanga

import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceId
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmangaCollectionPagesTest {

    private fun gallery(
        id: String,
        pages: Int,
        chapters: Int? = null,
    ) = SourceGallery(
        source = SourceId.HTMANGA,
        id = id,
        title = "title-$id",
        pageCount = pages,
        chapterCount = chapters,
    )

    @Test
    fun storePersistsSuccessAndUsesChapterCountAsVersion() {
        val dir = Files.createTempDirectory("htmanga-collection-store").toFile()
        try {
            val file = File(dir, "collection-pages.tsv")
            var clock = 1_000L
            val store = HtmangaCollectionPageStore(file = file, now = { clock })
            assertEquals(CollectionPagesLookup.Missing, store.lookup("404191", 6))
            store.putSuccess("404191", 6, 840)
            assertEquals(CollectionPagesLookup.Hit(840), store.lookup("404191", 6))
            // 合集新增章节后列表话数变了，旧总页数不能再用
            assertEquals(CollectionPagesLookup.Missing, store.lookup("404191", 7))

            val reloaded = HtmangaCollectionPageStore(file = file, now = { clock })
            assertEquals(CollectionPagesLookup.Hit(840), reloaded.lookup("404191", 6))

            clock += 8L * 24 * 60 * 60 * 1000
            assertEquals(CollectionPagesLookup.Missing, store.lookup("404191", 6))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun storeKeepsFailureOnlyInMemoryAndCoolsDown() {
        val dir = Files.createTempDirectory("htmanga-collection-failure").toFile()
        try {
            val file = File(dir, "collection-pages.tsv")
            var clock = 1_000L
            val store = HtmangaCollectionPageStore(file = file, now = { clock })
            store.putFailure("412455", 6)
            assertEquals(CollectionPagesLookup.CoolingDown, store.lookup("412455", 6))
            // 失败不落盘
            val reloaded = HtmangaCollectionPageStore(file = file, now = { clock })
            assertEquals(CollectionPagesLookup.Missing, reloaded.lookup("412455", 6))
            clock += 6L * 60 * 1000
            assertEquals(CollectionPagesLookup.Missing, store.lookup("412455", 6))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun storeIgnoresCorruptDiskCache() {
        val dir = Files.createTempDirectory("htmanga-collection-corrupt").toFile()
        try {
            val file = File(dir, "collection-pages.tsv").apply { writeText("garbage\n404191\tbad\n") }
            val store = HtmangaCollectionPageStore(file = file)
            assertEquals(CollectionPagesLookup.Missing, store.lookup("404191", 6))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun enricherOnlyFetchesCollectionsAndReusesCache() = runBlocking {
        val store = HtmangaCollectionPageStore(file = null)
        val fetches = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val enricher = HtmangaCollectionEnricher(
                store = store,
                scope = scope,
                fetch = { id ->
                    fetches += id
                    when (id) {
                        "c1" -> 840
                        "c2" -> 199
                        else -> null
                    }
                },
            )
            val input = listOf(
                gallery("single", pages = 62),
                gallery("c1", pages = 0, chapters = 6),
                gallery("c2", pages = 0, chapters = 6),
                gallery("bad", pages = 0, chapters = 4),
            )
            val first = enricher.enrich(input, budgetMs = 1_000)
            assertEquals(listOf("c1", "c2", "bad"), fetches)
            assertEquals(62, first[0].pageCount)
            assertEquals(840, first[1].pageCount)
            assertEquals(199, first[2].pageCount)
            assertEquals(0, first[3].pageCount)
            assertEquals(4, first[3].chapterCount)

            val second = enricher.enrich(input, budgetMs = 1_000)
            assertEquals(listOf("c1", "c2", "bad"), fetches)
            assertEquals(840, second[1].pageCount)
            assertEquals(199, second[2].pageCount)
            assertEquals(0, second[3].pageCount)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun enricherFailureCoolsDownThenRetriesAfterFiveMinutes() = runBlocking {
        var clock = 10_000L
        val store = HtmangaCollectionPageStore(file = null, now = { clock })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var calls = 0
            val enricher = HtmangaCollectionEnricher(
                store = store,
                scope = scope,
                fetch = {
                    calls++
                    if (calls == 1) error("network down") else 840
                },
            )
            val input = listOf(gallery("c1", pages = 0, chapters = 6))
            assertEquals(0, enricher.enrich(input, budgetMs = 1_000).single().pageCount)
            assertEquals(0, enricher.enrich(input, budgetMs = 1_000).single().pageCount)
            assertEquals(1, calls)

            clock += 5L * 60 * 1000 + 1
            assertEquals(840, enricher.enrich(input, budgetMs = 1_000).single().pageCount)
            assertEquals(2, calls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun enricherLimitsConcurrencyToTwo() = runBlocking {
        val store = HtmangaCollectionPageStore(file = null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        try {
            val enricher = HtmangaCollectionEnricher(
                store = store,
                scope = scope,
                maxConcurrent = 2,
                fetch = {
                    val current = active.incrementAndGet()
                    maxActive.updateAndGet { maxOf(it, current) }
                    delay(30)
                    active.decrementAndGet()
                    100
                },
            )
            val input = (1..6).map { gallery("c$it", pages = 0, chapters = 2) }
            val out = enricher.enrich(input, budgetMs = 2_000)
            assertTrue(out.all { it.pageCount == 100 })
            assertEquals(2, maxActive.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun mergeCollectionPagesOnlyFillsMatchingUnknownCollections() {
        val current = listOf(
            gallery("single", pages = 62),
            gallery("c1", pages = 0, chapters = 6),
            gallery("c2", pages = 50, chapters = 2),
            gallery("c3", pages = 0, chapters = 3),
        )
        val enriched = listOf(
            gallery("c1", pages = 840, chapters = 6),
            // 已有页数的不覆盖
            gallery("c2", pages = 999, chapters = 2),
            // 话数不一致（合集改版）的不认
            gallery("c3", pages = 120, chapters = 4),
            gallery("new", pages = 10, chapters = 1),
        )
        val merged = mergeCollectionPages(current, enriched)
        assertEquals(listOf("single", "c1", "c2", "c3"), merged.map { it.id })
        assertEquals(62, merged[0].pageCount)
        assertEquals(840, merged[1].pageCount)
        assertEquals(50, merged[2].pageCount)
        assertEquals(0, merged[3].pageCount)
        assertNull(merged.first { it.id == "single" }.chapterCount)
    }

    @Test
    fun cardMetaNeverShowsZeroP() {
        assertNull(htmangaCardMeta(0, null))
        assertEquals("6 话", htmangaCardMeta(0, 6))
        assertEquals("6 话 · 840 页", htmangaCardMeta(840, 6))
        assertEquals("62 页", htmangaCardMeta(62, null))
        assertEquals("62 页", htmangaCardMeta(62, 0))
    }
}
