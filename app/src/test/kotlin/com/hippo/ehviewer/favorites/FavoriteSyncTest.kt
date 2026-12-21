package com.hippo.ehviewer.favorites

import com.ehviewer.core.model.BaseGalleryInfo
import com.ehviewer.core.model.SiteKey
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `FavoriteSync` 的源去重与分页语义。
 *
 * 重点：E 站不能被 EH 网络收藏夹 + 注册表循环处理两遍；各源必须按自己的结束信号翻到真正结束，
 * 不能按 50 条/3 页/10 页硬停；中途失败或达到安全上限时，已写入的条数仍要如实计数并标记不完整。
 */
class FavoriteSyncTest {

    // ---------- E 站只处理一次 ----------

    @Test
    fun ehIsNotProcessedAgainBySourceLoop() = runBlocking {
        val ehLocal = FakeSource(SiteKey.EH) {
            error("EH 不应在 SourceFavorites 循环里再拉一遍")
        }
        val nhentai = FakeSource(SiteKey.NHENTAI) { page ->
            when (page) {
                1 -> FavoriteBatch(listOf(item(1, "a"), item(2, "b")), hasMore = false)
                else -> error("nhentai 不应请求第 $page 页")
            }
        }
        val ehImported = mutableListOf<Long>()
        val mirrored = mutableListOf<String>()

        val result = FavoriteSync.syncAll(
            sources = listOf(ehLocal, nhentai),
            syncEh = {
                ehImported += 100L
                FavoriteSync.SourceOutcome(SiteKey.EH, imported = 1, status = FavoriteSync.SourceStatus.COMPLETE)
            },
            syncRemote = { source ->
                FavoriteSync.syncRemote(source) { site, item -> mirrored += "$site:${item.galleryId}" }
            },
        )

        assertEquals(listOf(100L), ehImported)
        assertTrue("注册表里的 EhSourceFavorites 必须被跳过", ehLocal.requestedPages.isEmpty())
        assertEquals(listOf("nhentai:1", "nhentai:2"), mirrored)
        assertEquals("E 站只计一次，不能把本地表再数一遍", 3, result.imported)
        assertTrue(result.failedSources.isEmpty())
    }

    @Test
    fun skippedEhStillAllowsOtherSources() = runBlocking {
        val nhentai = FakeSource(SiteKey.NHENTAI) { FavoriteBatch(listOf(item(1, "a")), hasMore = false) }
        val result = FavoriteSync.syncAll(
            sources = listOf(FakeSource(SiteKey.EH) { error("不应被拉取") }, nhentai),
            syncEh = { FavoriteSync.SourceOutcome(SiteKey.EH, imported = 0, status = FavoriteSync.SourceStatus.SKIPPED) },
            syncRemote = { source -> FavoriteSync.syncRemote(source) { _, _ -> } },
        )
        assertEquals(1, result.imported)
        assertTrue(result.failedSources.isEmpty())
    }

    // ---------- 其它源：按源信号翻页，不硬停 ----------

    @Test
    fun remotePaginationContinuesPastFiftyAndThreePages() = runBlocking {
        val pages = (1..4).map { page -> (1..25).map { index -> item(page * 100 + index, "t$page-$index") } }
        val source = FakeSource(SiteKey.NHENTAI) { page ->
            FavoriteBatch(pages[page - 1], hasMore = page < pages.size)
        }
        val mirrored = mutableListOf<Long>()

        val outcome = FavoriteSync.syncRemote(source) { _, item -> mirrored += item.galleryId }

        assertEquals("必须按 hasMore 翻到第 4 页，不能被 50 条或旧 3 页上限截断", listOf(1, 2, 3, 4), source.requestedPages)
        assertEquals(100, outcome.imported)
        assertEquals(100, mirrored.size)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, outcome.status)
    }

    @Test
    fun fullPageWithServerEndSignalStopsWithoutExtraRequest() = runBlocking {
        val source = FakeSource("nhentai") { page ->
            when (page) {
                1 -> FavoriteBatch((1..50).map { item(it, "t$it") }, hasMore = false)
                else -> error("服务端已说没有下一页，不应再请求第 $page 页")
            }
        }

        val outcome = FavoriteSync.syncRemote(source) { _, _ -> }

        assertEquals(listOf(1), source.requestedPages)
        assertEquals(50, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, outcome.status)
    }

    @Test
    fun listOnlySourceFallsBackToEmptyPageTermination() = runBlocking {
        val source = ListOnlySource("jm") { page ->
            when (page) {
                1 -> (1..50).map { item(it, "t$it") }
                2 -> (51..70).map { item(it, "t$it") }
                else -> emptyList()
            }
        }

        val outcome = FavoriteSync.syncRemote(source) { _, _ -> }

        assertEquals("旧实现只提供 list(page) 时继续翻到空页", listOf(1, 2, 3), source.requestedPages)
        assertEquals(70, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, outcome.status)
    }

    @Test
    fun emptyPageEndsEvenIfServerClaimsMore() = runBlocking {
        val source = FakeSource("picacg") { page ->
            when (page) {
                1 -> FavoriteBatch(listOf(item(1, "a"), item(2, "b")), hasMore = true)
                else -> FavoriteBatch(emptyList(), hasMore = true)
            }
        }

        val outcome = FavoriteSync.syncRemote(source) { _, _ -> }

        assertEquals(listOf(1, 2), source.requestedPages)
        assertEquals(2, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, outcome.status)
    }

    @Test
    fun duplicateItemsAcrossOverlappingPagesAreMirroredAndCountedOnce() = runBlocking {
        val source = FakeSource("jm") { page ->
            when (page) {
                1 -> FavoriteBatch(listOf(item(1, "a"), item(2, "b"), item(3, "c")), hasMore = true)
                else -> FavoriteBatch(listOf(item(3, "c"), item(4, "d")), hasMore = false)
            }
        }
        val mirrored = mutableListOf<Long>()

        val outcome = FavoriteSync.syncRemote(source) { _, item -> mirrored += item.galleryId }

        assertEquals(listOf(1L, 2L, 3L, 4L), mirrored)
        assertEquals(4, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, outcome.status)
    }

    // ---------- 失败 / 未登录 / 上限 ----------

    @Test
    fun failureKeepsImportedCountAndOtherSourcesContinue() = runBlocking {
        val bad = FakeSource(SiteKey.NHENTAI) { page ->
            when (page) {
                1 -> FavoriteBatch(listOf(item(1, "a"), item(2, "b")), hasMore = true)
                else -> throw IOException("timeout")
            }
        }
        val good = FakeSource(SiteKey.JM) { FavoriteBatch(listOf(item(10, "x")), hasMore = false) }
        val mirrored = mutableListOf<String>()

        val result = FavoriteSync.syncAll(
            sources = listOf(bad, good),
            syncEh = { FavoriteSync.SourceOutcome(SiteKey.EH, imported = 0, status = FavoriteSync.SourceStatus.SKIPPED) },
            syncRemote = { source ->
                FavoriteSync.syncRemote(source) { site, item -> mirrored += "$site:${item.galleryId}" }
            },
        )

        assertEquals("失败页之前的 2 条 + 其它源 1 条都要计入", 3, result.imported)
        assertEquals(listOf(SiteKey.NHENTAI), result.failedSources)
        assertEquals(listOf(1, 2), bad.requestedPages)
        assertEquals(listOf("nhentai:1", "nhentai:2", "jm:10"), mirrored)
    }

    @Test
    fun notSignedInIsSkippedNotFailed() = runBlocking {
        val unsigned = FakeSource("nhentai") { throw FavoritesNotSignedInException("nhentai") }
        val signed = FakeSource(SiteKey.JM) { FavoriteBatch(listOf(item(1, "a")), hasMore = false) }

        val skipped = FavoriteSync.syncRemote(unsigned) { _, _ -> }
        assertEquals(FavoriteSync.SourceStatus.SKIPPED, skipped.status)

        val result = FavoriteSync.syncAll(
            sources = listOf(unsigned, signed),
            syncEh = { FavoriteSync.SourceOutcome(SiteKey.EH, imported = 0, status = FavoriteSync.SourceStatus.SKIPPED) },
            syncRemote = { source -> FavoriteSync.syncRemote(source) { _, _ -> } },
        )
        assertEquals(1, result.imported)
        assertTrue("没登录不算失败，不能再把用户名下的源报成失败", result.failedSources.isEmpty())
    }

    @Test
    fun notSignedInAfterPartialPageIsIncomplete() = runBlocking {
        val source = FakeSource("nhentai") { page ->
            when (page) {
                1 -> FavoriteBatch(listOf(item(1, "a")), hasMore = true)
                else -> throw FavoritesNotSignedInException("nhentai")
            }
        }
        val outcome = FavoriteSync.syncRemote(source) { _, _ -> }
        assertEquals(1, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.INCOMPLETE, outcome.status)
    }

    @Test
    fun pageLimitMarksSourceIncompleteAndKeepsCount() = runBlocking {
        val source = FakeSource("picacg") { page ->
            FavoriteBatch((1..2).map { item(page * 10 + it, "t") }, hasMore = true)
        }

        val outcome = FavoriteSync.syncRemote(source, mirror = { _, _ -> }, maxPages = 3)

        assertEquals(listOf(1, 2, 3), source.requestedPages)
        assertEquals(6, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.INCOMPLETE, outcome.status)
    }

    @Test
    fun failureOfOneSourceDoesNotReturnCompleteResult() = runBlocking {
        val bad = FakeSource("picacg") { throw IOException("boom") }
        val result = FavoriteSync.syncAll(
            sources = listOf(bad),
            syncEh = { FavoriteSync.SourceOutcome(SiteKey.EH, 0, FavoriteSync.SourceStatus.SKIPPED) },
            syncRemote = { source -> FavoriteSync.syncRemote(source) { _, _ -> } },
        )
        assertEquals(0, result.imported)
        assertEquals(listOf("picacg"), result.failedSources)
    }

    // ---------- E 站分页：按 next 游标翻到结束 ----------

    @Test
    fun ehFollowsNextCursorPastTenPages() = runBlocking {
        val pages = (1..12).map { page -> listOf(gallery(page.toLong())) }
        val fetchedCursors = mutableListOf<String?>()
        val mirrored = mutableListOf<Long>()

        val outcome = FavoriteSync.syncEh(
            mirror = { mirrored += it.gid },
            fetchPage = { next ->
                fetchedCursors += next
                val page = if (next == null) 1 else next.removePrefix("cursor-").toInt() + 1
                FavoriteSync.EhPage(
                    entries = pages[page - 1],
                    next = if (page < pages.size) "cursor-$page" else null,
                )
            },
        )

        assertEquals("不能被旧 10 页上限截断", 12, fetchedCursors.size)
        assertEquals(listOf<String?>(null, "cursor-1", "cursor-2", "cursor-3", "cursor-4", "cursor-5", "cursor-6", "cursor-7", "cursor-8", "cursor-9", "cursor-10", "cursor-11"), fetchedCursors)
        assertEquals(12, mirrored.size)
        assertEquals(12, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, outcome.status)
    }

    @Test
    fun ehRepeatedCursorStopsAndIsIncomplete() = runBlocking {
        val cursors = mutableListOf<String?>()
        val mirrored = mutableListOf<Long>()
        val outcome = FavoriteSync.syncEh(
            mirror = { mirrored += it.gid },
            fetchPage = { next ->
                cursors += next
                when (next) {
                    null -> FavoriteSync.EhPage(listOf(gallery(1)), next = "loop")
                    else -> FavoriteSync.EhPage(listOf(gallery(2)), next = "loop")
                }
            },
        )

        assertEquals(listOf<String?>(null, "loop"), cursors)
        assertEquals(listOf(1L, 2L), mirrored)
        assertEquals(2, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.INCOMPLETE, outcome.status)
    }

    @Test
    fun ehFailureAfterFirstPageKeepsCount() = runBlocking {
        val outcome = FavoriteSync.syncEh(
            mirror = { },
            fetchPage = { next ->
                if (next == null) {
                    FavoriteSync.EhPage(listOf(gallery(1), gallery(2)), next = "next-page")
                } else {
                    throw IOException("network down")
                }
            },
        )
        assertEquals(2, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.INCOMPLETE, outcome.status)
    }

    @Test
    fun ehDuplicateGidAcrossPagesIsMirroredOnce() = runBlocking {
        val mirrored = mutableListOf<Long>()
        val outcome = FavoriteSync.syncEh(
            mirror = { mirrored += it.gid },
            fetchPage = { next ->
                when (next) {
                    null -> FavoriteSync.EhPage(listOf(gallery(1), gallery(2)), next = "page-2")
                    else -> FavoriteSync.EhPage(listOf(gallery(2), gallery(3)), next = null)
                }
            },
        )
        assertEquals(listOf(1L, 2L, 3L), mirrored)
        assertEquals(3, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, outcome.status)
    }

    @Test
    fun ehEmptyPageEndsEvenWithNextCursor() = runBlocking {
        val outcome = FavoriteSync.syncEh(
            mirror = { },
            fetchPage = { FavoriteSync.EhPage(emptyList(), next = "should-not-be-followed") },
        )
        assertEquals(0, outcome.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, outcome.status)
    }

    // ---------- 隐藏标记：同步跳过，重新收藏清标记后恢复 ----------

    @Test
    fun hiddenEhFavoriteIsSkippedAndRestoredAfterMarkerClears() = runBlocking {
        val hidden = mutableSetOf(FavoriteKey(SiteKey.EH, 1L))
        val mirrored = mutableListOf<Long>()
        val fetchPage: suspend (String?) -> FavoriteSync.EhPage = {
            FavoriteSync.EhPage(listOf(gallery(1), gallery(2)), next = null)
        }
        val isHidden: suspend (String, Long) -> Boolean = { site, gid ->
            FavoriteKey(site, gid) in hidden
        }

        val skipped = FavoriteSync.syncEh(
            mirror = { mirrored += it.gid },
            fetchPage = fetchPage,
            isHidden = isHidden,
        )
        assertEquals(listOf(2L), mirrored)
        assertEquals(1, skipped.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, skipped.status)

        hidden.clear()
        mirrored.clear()
        val restored = FavoriteSync.syncEh(
            mirror = { mirrored += it.gid },
            fetchPage = fetchPage,
            isHidden = isHidden,
        )
        assertEquals(listOf(1L, 2L), mirrored)
        assertEquals(2, restored.imported)
        assertEquals(FavoriteSync.SourceStatus.COMPLETE, restored.status)
    }

    @Test
    fun hiddenRemoteFavoriteIsSkippedAndRestoredAfterExplicitMarkerClear() = runBlocking {
        val dir = Files.createTempDirectory("hw-sync-hidden").toFile()
        val file = java.io.File(dir, "hidden.tsv")
        try {
            val store = FavoriteHiddenStore(file, log = { _, _ -> })
            assertEquals(MarkerChange.CHANGED, store.markHidden(SiteKey.NHENTAI, 1L))
            val source = FakeSource(SiteKey.NHENTAI) {
                FavoriteBatch(listOf(item(1, "a"), item(2, "b")), hasMore = false)
            }
            val mirrored = mutableListOf<Long>()
            val isHidden: suspend (String, Long) -> Boolean = { site, gid -> store.isHidden(site, gid) }

            val skipped = FavoriteSync.syncRemote(source, isHidden = isHidden) { _, item ->
                mirrored += item.galleryId
            }
            assertEquals("隐藏条目不应镜像进本地收藏", listOf(2L), mirrored)
            assertEquals(1, skipped.imported)
            assertEquals(FavoriteSync.SourceStatus.COMPLETE, skipped.status)

            assertEquals(MarkerChange.CHANGED, store.clearHidden(SiteKey.NHENTAI, 1L))
            mirrored.clear()
            val restored = FavoriteSync.syncRemote(source, isHidden = isHidden) { _, item ->
                mirrored += item.galleryId
            }
            assertEquals("清掉隐藏标记后应恢复同步", listOf(1L, 2L), mirrored)
            assertEquals(2, restored.imported)
            assertEquals(FavoriteSync.SourceStatus.COMPLETE, restored.status)
        } finally {
            dir.deleteRecursively()
        }
    }

    // ---------- 各源结束信号 ----------

    @Test
    fun nhentaiEndSignalUsesNumPages() {
        assertTrue(nhentaiFavoritesHasMore(page = 1, numPages = 3, itemCount = 25))
        assertTrue(nhentaiFavoritesHasMore(page = 2, numPages = 3, itemCount = 25))
        assertEquals(false, nhentaiFavoritesHasMore(page = 3, numPages = 3, itemCount = 5))
        assertEquals(false, nhentaiFavoritesHasMore(page = 1, numPages = 0, itemCount = 0))
        assertTrue("缺 num_pages 时非空继续翻，靠空页结束", nhentaiFavoritesHasMore(page = 1, numPages = 0, itemCount = 25))
    }

    @Test
    fun jmEndSignalUsesTotalAndTwentyPerPage() {
        assertTrue(jmFavoritesHasMore(page = 1, total = 21, itemCount = 20))
        assertEquals(false, jmFavoritesHasMore(page = 2, total = 21, itemCount = 1))
        assertEquals(false, jmFavoritesHasMore(page = 2, total = 40, itemCount = 20))
        assertTrue("缺 total 时满页继续", jmFavoritesHasMore(page = 1, total = 0, itemCount = 20))
        assertEquals(false, jmFavoritesHasMore(page = 2, total = 0, itemCount = 5))
        assertEquals(false, jmFavoritesHasMore(page = 1, total = 100, itemCount = 0))
    }

    @Test
    fun nhentaiSourceFetchPageCarriesGatewayHasMore() = runBlocking {
        val gateway = object : NhentaiFavoritesGateway {
            override suspend fun state(galleryId: Long) = false
            override suspend fun set(galleryId: Long, favorited: Boolean) = favorited
            override suspend fun page(page: Int) = error("fetchPage 应使用带信号的 pageInfo")
            override suspend fun pageInfo(page: Int) = NhentaiFavoritesPage(
                items = listOf(11L to "English"),
                hasMore = false,
            )
        }
        val favorites = NhentaiSourceFavorites(gateway) { true }
        val batch = favorites.fetchPage(2)
        assertEquals(listOf(FavoriteItem(11L, "English")), batch.items)
        assertEquals(false, batch.hasMore)
    }

    @Test
    fun jmSourceFetchPageCarriesGatewayHasMore() = runBlocking {
        val gateway = object : JmFavoritesGateway {
            override suspend fun state(albumId: Long) = false
            override suspend fun toggle(albumId: Long) = true
            override suspend fun page(page: Int) = error("fetchPage 应使用带信号的 pageInfo")
            override suspend fun pageInfo(page: Int) = JmFavoritesPage(
                items = listOf(9L to "JM"),
                hasMore = true,
            )
        }
        val favorites = JmSourceFavorites(gateway) { true }
        val batch = favorites.fetchPage(1)
        assertEquals(listOf(FavoriteItem(9L, "JM")), batch.items)
        assertEquals(true, batch.hasMore)
    }

    @Test
    fun picacgSourceFetchPageCarriesGatewayHasMore() = runBlocking {
        val fullId = "5f7a1b2c3d4e5f6a7b8c9d0e"
        val gateway = object : PicacgFavoritesGateway {
            override suspend fun state(fullId: String) = false
            override suspend fun set(fullId: String, favorite: Boolean) = Unit
            override suspend fun page(page: Int) = error("fetchPage 应使用带信号的 pageInfo")
            override suspend fun pageInfo(page: Int) = PicacgFavoritesPage(
                items = listOf(fullId to "本子"),
                hasMore = true,
            )
        }
        val favorites = PicacgSourceFavorites(gateway, { true }, { null })
        val batch = favorites.fetchPage(1)
        assertEquals(1, batch.items.size)
        assertEquals(fullId, batch.items[0].extra)
        assertEquals("本子", batch.items[0].title)
        assertEquals(true, batch.hasMore)
    }

    private fun item(gid: Long, title: String) = FavoriteItem(galleryId = gid, title = title)

    private fun item(gid: Int, title: String) = item(gid.toLong(), title)

    private fun gallery(gid: Long) = BaseGalleryInfo(gid = gid, title = "g$gid", token = "tok$gid")

    private class FakeSource(
        override val source: String,
        private val fetch: suspend (Int) -> FavoriteBatch,
    ) : SourceFavorites {
        val requestedPages = mutableListOf<Int>()

        override suspend fun isFavorite(galleryId: Long, extra: String?): Boolean = false
        override suspend fun add(galleryId: Long, title: String, extra: String?): Boolean = false
        override suspend fun remove(galleryId: Long, extra: String?): Boolean = false
        override suspend fun list(page: Int): List<FavoriteItem> = fetch(page).items

        override suspend fun fetchPage(page: Int): FavoriteBatch {
            requestedPages += page
            return fetch(page)
        }
    }

    private class ListOnlySource(
        override val source: String,
        private val pages: suspend (Int) -> List<FavoriteItem>,
    ) : SourceFavorites {
        val requestedPages = mutableListOf<Int>()

        override suspend fun isFavorite(galleryId: Long, extra: String?): Boolean = false
        override suspend fun add(galleryId: Long, title: String, extra: String?): Boolean = false
        override suspend fun remove(galleryId: Long, extra: String?): Boolean = false

        override suspend fun list(page: Int): List<FavoriteItem> {
            requestedPages += page
            return pages(page)
        }
    }
}
