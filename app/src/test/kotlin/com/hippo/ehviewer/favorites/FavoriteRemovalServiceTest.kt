package com.hippo.ehviewer.favorites

import com.ehviewer.core.model.SiteKey
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FavoriteRemovalServiceTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("hw-favorite-removal").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun canRemoveRemoteCoversAllSixSources() {
        val matrix = mapOf(
            SiteKey.EH to false,
            SiteKey.HITOMI to false,
            SiteKey.HTMANGA to false,
            SiteKey.NHENTAI to true,
            SiteKey.JM to true,
            SiteKey.PICACG to true,
        )
        matrix.forEach { (site, expected) ->
            assertEquals("canRemoveRemote($site)", expected, FavoriteRemoval.canRemoveRemote(site))
        }
    }

    @Test
    fun localOnlyForSyncSourcesMarksHiddenAndRemovesLocal() = runBlocking {
        val hidden = newStore()
        val backend = FakeBackend()
        val service = FavoriteRemovalService(hidden, backend)

        listOf(SiteKey.EH, SiteKey.NHENTAI, SiteKey.JM, SiteKey.PICACG).forEachIndexed { index, site ->
            val gid = 100L + index
            backend.local += site to gid

            assertEquals(
                FavoriteRemoval.Result.LocalOnly(hiddenFromSync = true),
                service.removeLocalOnly(site, gid),
            )
            assertFalse("$site 本地收藏应已移除", (site to gid) in backend.local)
            assertTrue("$site 应写入隐藏标记", hidden.isHidden(site, gid))
            assertTrue((site to gid) in backend.removed)
        }
    }

    @Test
    fun localOnlyForPureLocalSourcesDoesNotWriteMarker() = runBlocking {
        val file = File(dir, "hidden.tsv")
        val hidden = FavoriteHiddenStore(file)
        val backend = FakeBackend()
        val service = FavoriteRemovalService(hidden, backend)

        listOf(SiteKey.HITOMI, SiteKey.HTMANGA).forEachIndexed { index, site ->
            val gid = 200L + index
            backend.local += site to gid

            assertEquals(
                FavoriteRemoval.Result.LocalOnly(hiddenFromSync = false),
                service.removeLocalOnly(site, gid),
            )
            assertFalse((site to gid) in backend.local)
            assertFalse(hidden.isHidden(site, gid))
        }
        assertFalse("纯本地源不应创建隐藏标记文件", file.exists())
    }

    @Test
    fun localOnlyMarkFailureLeavesLocalFavoriteUntouched() = runBlocking {
        val hidden = FavoriteHiddenStore(
            file = File(dir, "hidden.tsv"),
            writeText = { _, _ -> false },
            log = { _, _ -> },
        )
        val backend = FakeBackend().apply { local += SiteKey.EH to 1L }
        val service = FavoriteRemovalService(hidden, backend)

        val result = service.removeLocalOnly(SiteKey.EH, 1L)

        assertEquals(FavoriteRemoval.FailureKind.HIDDEN_MARK_FAILED, (result as FavoriteRemoval.Result.Failed).kind)
        assertTrue((SiteKey.EH to 1L) in backend.local)
        assertTrue(backend.removed.isEmpty())
        assertFalse(hidden.isHidden(SiteKey.EH, 1L))
    }

    @Test
    fun localOnlyDeleteFailureRollsBackNewMarker() = runBlocking {
        val hidden = newStore()
        val backend = FakeBackend().apply {
            local += SiteKey.EH to 1L
            removeFailure = IOException("db write failed")
        }
        val service = FavoriteRemovalService(hidden, backend)

        val result = service.removeLocalOnly(SiteKey.EH, 1L)

        assertEquals(FavoriteRemoval.FailureKind.LOCAL_REMOVE_FAILED, (result as FavoriteRemoval.Result.Failed).kind)
        assertTrue("本地收藏未被删", (SiteKey.EH to 1L) in backend.local)
        assertFalse("本次新加的标记应回滚", hidden.isHidden(SiteKey.EH, 1L))
    }

    @Test
    fun localOnlyDeleteFailureKeepsPreExistingMarker() = runBlocking {
        val hidden = newStore()
        assertEquals(MarkerChange.CHANGED, hidden.markHidden(SiteKey.EH, 1L))
        val backend = FakeBackend().apply {
            local += SiteKey.EH to 1L
            removeFailure = IOException("db write failed")
        }
        val service = FavoriteRemovalService(hidden, backend)

        val result = service.removeLocalOnly(SiteKey.EH, 1L)

        assertTrue(result is FavoriteRemoval.Result.Failed)
        assertTrue((SiteKey.EH to 1L) in backend.local)
        assertTrue("原本已有的标记不该被回滚", hidden.isHidden(SiteKey.EH, 1L))
    }

    @Test
    fun remoteCancelSuccessRemovesLocalAndClearsMarkerForSupportedSources() = runBlocking {
        listOf(SiteKey.NHENTAI, SiteKey.JM, SiteKey.PICACG).forEachIndexed { index, site ->
            val hidden = newStore("hidden-$index.tsv")
            val backend = FakeBackend()
            val remote = FakeRemoteSource(site)
            backend.sources[site] = remote
            val gid = 300L + index
            backend.local += site to gid
            assertEquals(MarkerChange.CHANGED, hidden.markHidden(site, gid))
            val service = FavoriteRemovalService(hidden, backend)

            val result = service.removeWithRemote(site, gid, extra = "full-$site-$gid")

            assertEquals(FavoriteRemoval.Result.RemoteAndLocal, result)
            assertEquals(listOf(gid to "full-$site-$gid"), remote.calls)
            assertFalse((site to gid) in backend.local)
            assertFalse("成功后应清隐藏标记", hidden.isHidden(site, gid))
        }
    }

    @Test
    fun remoteFalseLeavesLocalAndMarkerUntouched() = runBlocking {
        val hidden = newStore()
        val backend = FakeBackend().apply { local += SiteKey.NHENTAI to 5L }
        val remote = FakeRemoteSource(SiteKey.NHENTAI).apply { result = false }
        backend.sources[SiteKey.NHENTAI] = remote
        assertEquals(MarkerChange.CHANGED, hidden.markHidden(SiteKey.NHENTAI, 5L))
        val service = FavoriteRemovalService(hidden, backend)

        val result = service.removeWithRemote(SiteKey.NHENTAI, 5L, extra = null)

        assertEquals(FavoriteRemoval.FailureKind.SITE_NOT_REMOVED, (result as FavoriteRemoval.Result.Failed).kind)
        assertFalse(result.remoteCanceled)
        assertTrue((SiteKey.NHENTAI to 5L) in backend.local)
        assertTrue(hidden.isHidden(SiteKey.NHENTAI, 5L))
        assertTrue(backend.removed.isEmpty())
        assertEquals(listOf(5L to null), remote.calls)
    }

    @Test
    fun remoteNotSignedInLeavesLocalAndMarkerUntouched() = runBlocking {
        val hidden = newStore()
        val backend = FakeBackend().apply { local += SiteKey.JM to 6L }
        val remote = FakeRemoteSource(SiteKey.JM).apply {
            failure = FavoritesNotSignedInException(SiteKey.JM, "禁漫还没登录")
        }
        backend.sources[SiteKey.JM] = remote
        val service = FavoriteRemovalService(hidden, backend)

        val result = service.removeWithRemote(SiteKey.JM, 6L)

        val failed = result as FavoriteRemoval.Result.Failed
        assertEquals(FavoriteRemoval.FailureKind.NOT_SIGNED_IN, failed.kind)
        assertEquals("禁漫还没登录", failed.reason)
        assertFalse(failed.remoteCanceled)
        assertTrue((SiteKey.JM to 6L) in backend.local)
        assertFalse(hidden.isHidden(SiteKey.JM, 6L))
        assertTrue(backend.removed.isEmpty())
    }

    @Test
    fun remoteRequestFailureLeavesLocalAndMarkerUntouched() = runBlocking {
        val hidden = newStore()
        val backend = FakeBackend().apply { local += SiteKey.PICACG to 7L }
        val remote = FakeRemoteSource(SiteKey.PICACG).apply {
            failure = FavoritesRequestException(SiteKey.PICACG, "timeout")
        }
        backend.sources[SiteKey.PICACG] = remote
        assertEquals(MarkerChange.CHANGED, hidden.markHidden(SiteKey.PICACG, 7L))
        val service = FavoriteRemovalService(hidden, backend)

        val result = service.removeWithRemote(SiteKey.PICACG, 7L, extra = "abcdef0123456789abcdef01")

        val failed = result as FavoriteRemoval.Result.Failed
        assertEquals(FavoriteRemoval.FailureKind.REQUEST_FAILED, failed.kind)
        assertTrue(failed.reason.contains("timeout"))
        assertFalse(failed.remoteCanceled)
        assertTrue((SiteKey.PICACG to 7L) in backend.local)
        assertTrue(hidden.isHidden(SiteKey.PICACG, 7L))
        assertTrue(backend.removed.isEmpty())
    }

    @Test
    fun unsupportedSourcesRejectRemoteCancelWithoutTouchingAnything() = runBlocking {
        listOf(SiteKey.EH, SiteKey.HITOMI, SiteKey.HTMANGA).forEach { site ->
            val hidden = newStore("hidden-unsupported.tsv")
            val backend = FakeBackend().apply { local += site to 8L }
            assertEquals(MarkerChange.CHANGED, hidden.markHidden(site, 8L))
            val service = FavoriteRemovalService(hidden, backend)

            val result = service.removeWithRemote(site, 8L, extra = null)

            val failed = result as FavoriteRemoval.Result.Failed
            assertEquals(FavoriteRemoval.FailureKind.UNSUPPORTED, failed.kind)
            assertFalse(failed.remoteCanceled)
            assertTrue((site to 8L) in backend.local)
            assertTrue(hidden.isHidden(site, 8L))
            assertTrue(backend.removed.isEmpty())
        }
    }

    @Test
    fun remoteSuccessButLocalDeleteFailureReportsPartialAndKeepsMarker() = runBlocking {
        val hidden = newStore()
        val backend = FakeBackend().apply {
            local += SiteKey.NHENTAI to 9L
            removeFailure = IOException("local db busy")
        }
        backend.sources[SiteKey.NHENTAI] = FakeRemoteSource(SiteKey.NHENTAI)
        assertEquals(MarkerChange.CHANGED, hidden.markHidden(SiteKey.NHENTAI, 9L))
        val service = FavoriteRemovalService(hidden, backend)

        val result = service.removeWithRemote(SiteKey.NHENTAI, 9L)

        val failed = result as FavoriteRemoval.Result.Failed
        assertEquals(FavoriteRemoval.FailureKind.LOCAL_REMOVE_FAILED, failed.kind)
        assertTrue(failed.remoteCanceled)
        assertTrue((SiteKey.NHENTAI to 9L) in backend.local)
        assertTrue("站内已取消但本地未删时标记保持原样", hidden.isHidden(SiteKey.NHENTAI, 9L))
    }

    @Test
    fun remoteSuccessButMarkerClearFailureReportsPartial() = runBlocking {
        val file = File(dir, "hidden.tsv")
        val seeded = FavoriteHiddenStore(file)
        assertEquals(MarkerChange.CHANGED, seeded.markHidden(SiteKey.JM, 10L))
        val failing = FavoriteHiddenStore(file, writeText = { _, _ -> false }, log = { _, _ -> })
        val backend = FakeBackend().apply { local += SiteKey.JM to 10L }
        backend.sources[SiteKey.JM] = FakeRemoteSource(SiteKey.JM)
        val service = FavoriteRemovalService(failing, backend)

        val result = service.removeWithRemote(SiteKey.JM, 10L)

        val failed = result as FavoriteRemoval.Result.Failed
        assertEquals(FavoriteRemoval.FailureKind.HIDDEN_MARK_FAILED, failed.kind)
        assertTrue(failed.remoteCanceled)
        assertFalse((SiteKey.JM to 10L) in backend.local)
        assertTrue(failing.isHidden(SiteKey.JM, 10L))
        assertTrue("磁盘上的标记确实还在", FavoriteHiddenStore(file).isHidden(SiteKey.JM, 10L))
    }

    @Test
    fun canceledCoroutineIsNotSwallowedIntoFailedResult() = runBlocking {
        val hidden = newStore()
        val backend = FakeBackend().apply {
            local += SiteKey.EH to 1L
            removeFailure = kotlinx.coroutines.CancellationException("canceled")
        }
        val service = FavoriteRemovalService(hidden, backend)

        var canceled = false
        try {
            service.removeLocalOnly(SiteKey.EH, 1L)
        } catch (_: kotlinx.coroutines.CancellationException) {
            canceled = true
        }
        assertTrue("取消异常必须向上传播", canceled)
    }

    private fun newStore(name: String = "hidden.tsv"): FavoriteHiddenStore = FavoriteHiddenStore(File(dir, name), log = { _, _ -> })

    private class FakeBackend : FavoriteRemovalBackend {
        val local = mutableSetOf<Pair<String, Long>>()
        val removed = mutableListOf<Pair<String, Long>>()
        val sources = mutableMapOf<String, SourceFavorites>()
        var removeFailure: Throwable? = null

        override suspend fun removeLocalFavorite(site: String, gid: Long) {
            removeFailure?.let { throw it }
            removed += site to gid
            local.remove(site to gid)
        }

        override suspend fun sourceFavorites(site: String): SourceFavorites? = sources[site]
    }

    private class FakeRemoteSource(override val source: String) : SourceFavorites {
        var result = true
        var failure: Throwable? = null
        val calls = mutableListOf<Pair<Long, String?>>()

        override suspend fun isFavorite(galleryId: Long, extra: String?): Boolean = false

        override suspend fun add(galleryId: Long, title: String, extra: String?): Boolean = false

        override suspend fun remove(galleryId: Long, extra: String?): Boolean {
            calls += galleryId to extra
            failure?.let { throw it }
            return result
        }

        override suspend fun list(page: Int): List<FavoriteItem> = emptyList()
    }
}
