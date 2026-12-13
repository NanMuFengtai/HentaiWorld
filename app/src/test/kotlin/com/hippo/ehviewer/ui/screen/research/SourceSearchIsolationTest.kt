package com.hippo.ehviewer.ui.screen.research

import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「单站故障不影响其他站」的三条底线。
 *
 * 砖家 12-13 的五条优化里点名这条：一个源慢/挂，不能把整页拖住。
 * 这里不测墙上时间的精确值，只测**量级关系**：并行 ≈ 最慢的一家，串行 ≈ 各家之和。
 */
class SourceSearchIsolationTest {

    private fun mapping(source: ResearchSource = ResearchSource.NHENTAI) = MappedQuery(source = source, text = "love")

    private fun item(source: ResearchSource, id: String = "1") = ResearchItem(
        source = source,
        id = id,
        title = "t",
        pages = 1,
        language = null,
        payload = Any(),
    )

    private fun handler(source: ResearchSource, delayMs: Long = 0, fail: Throwable? = null) = object : SourceSearchHandler {
        override suspend fun fetch(
            mapping: MappedQuery,
            page: Int,
            nextUrl: String?,
            filter: SearchFilter?,
        ): SourceSearchPage {
            if (delayMs > 0) delay(delayMs)
            fail?.let { throw it }
            return SourceSearchPage(source, listOf(item(source)), hasMore = false)
        }
    }

    @Test
    fun allSourcesRunInParallelNotSequentially() = runBlocking {
        // 五家各 300ms：串行至少 1500ms，并行只需 ~300ms
        val handlers = ResearchSource.entries.associateWith { handler(it, delayMs = 300) }
        val api = SourceSearchApi(handlers, retryDelayMs = 1, timeoutMs = 5_000)

        val startedAt = System.nanoTime()
        val outcomes = api.searchAll("love", ResearchSource.EH)
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000

        assertEquals(ResearchSource.entries.size, outcomes.size)
        assertTrue("五家必须都有结果", outcomes.none { it.error != null })
        // 阈值放宽到 1200ms：CI 上有抖动，但离串行的 1500ms 仍有余量
        assertTrue("总耗时 $elapsedMs ms 像串行（应 ≈300ms，不该接近 1500ms）", elapsedMs < 1_200)
    }

    @Test
    fun hungSourceIsCappedByTimeoutWhileOthersStillReturn() = runBlocking {
        // nhentai 卡死 5s，单源超时 200ms：整页不能跟着等 5s
        val handlers = ResearchSource.entries.associateWith { source ->
            if (source == ResearchSource.NHENTAI) handler(source, delayMs = 5_000) else handler(source)
        }
        val api = SourceSearchApi(handlers, retryDelayMs = 1, timeoutMs = 200)

        val startedAt = System.nanoTime()
        val outcomes = api.searchAll("love", ResearchSource.EH)
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000

        val nhentai = outcomes.single { it.source == ResearchSource.NHENTAI }
        assertTrue("卡死的那个源要标成超时", nhentai.timedOut)
        assertNull(nhentai.page)
        assertTrue("超时文案要说明只影响这一段", nhentai.error!!.contains("超时"))

        val others = outcomes.filter { it.source != ResearchSource.NHENTAI }
        assertTrue("其余各家照常出结果", others.all { it.items.size == 1 && it.error == null })
        assertTrue("整页耗时 $elapsedMs ms 被卡死的那家拖住了（应远小于卡死的 5000ms）", elapsedMs < 3_000)
    }

    @Test
    fun fastSourceFinishesWithoutWaitingForSlowOne() {
        // 页面按源逐段渲染，前提是「快的先回来」——不能让快的那家等慢的
        runBlocking {
            val api = SourceSearchApi(
                mapOf(
                    ResearchSource.NHENTAI to handler(ResearchSource.NHENTAI, delayMs = 1_500),
                    ResearchSource.HTMANGA to handler(ResearchSource.HTMANGA),
                ),
                retryDelayMs = 1,
                timeoutMs = 5_000,
            )

            val slowJob = async { api.fetchPage(ResearchSource.NHENTAI, mapping(), page = 0) }
            val startedAt = System.nanoTime()
            api.fetchPage(ResearchSource.HTMANGA, mapping(), page = 0)
            val fastMs = (System.nanoTime() - startedAt) / 1_000_000
            val slowDone = slowJob.isCompleted

            assertTrue("快的那家 $fastMs ms 就回来了，却在等慢的（慢的已完成=$slowDone）", fastMs < 900)
            assertTrue("快的回来时慢的不该已经结束，否则这个用例测不到并行", !slowDone)
            slowJob.await()
        }
    }

    @Test
    fun oneSourceErrorLeavesOthersUntouched() = runBlocking {
        val handlers = ResearchSource.entries.associateWith { source ->
            if (source == ResearchSource.PICACG) handler(source, fail = IOException("需要登录")) else handler(source)
        }

        val outcomes = SourceSearchApi(handlers, retryDelayMs = 1, timeoutMs = 2_000)
            .searchAll("love", ResearchSource.EH)

        val picacg = outcomes.single { it.source == ResearchSource.PICACG }
        assertEquals("需要登录", picacg.error)
        assertTrue("报错的那个源不能有半截结果", picacg.items.isEmpty())
        assertTrue(
            "其余源照常",
            outcomes.filter { it.source != ResearchSource.PICACG }.all { it.items.size == 1 && it.error == null },
        )
    }
}
