package com.hippo.ehviewer.search

import com.ehviewer.core.model.SiteKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ⑤ 全源搜索本地标记：不再任意 notify 就全量重查。
 * 只处理结果页里的 key；下载进度/测速这类不改「已下载」归属的通知不查库；
 * 真正变的 key 只查自己；短窗口内多个 key 合并一次查询。
 */
class LocalMirrorSignalTest {
    private val eh1 = GalleryKey(SiteKey.EH, 1)
    private val eh2 = GalleryKey(SiteKey.EH, 2)
    private val hitomi1 = GalleryKey(SiteKey.HITOMI, 1)

    @Test
    fun ignoresUnrelatedKeysAndDownloadProgressNoise() = runBlocking {
        val signals = MutableSharedFlow<MirrorSignal>(extraBufferCapacity = 8)
        val queried = mutableListOf<List<GalleryKey>>()
        val emissions = mutableListOf<Map<GalleryKey, LocalMirrorState>>()
        val flow = LocalMirror.observeFromSignals(
            keys = listOf(eh1, eh2),
            signals = signals,
            windowMs = 0,
        ) { keys ->
            queried += keys.toList()
            keys.associateWith {
                // 初始都没标记；EH 1 的下载信号到来时变成已下载
                LocalMirrorState(downloaded = it == eh1 && queried.size > 1)
            }
        }
        val job = CoroutineScope(Dispatchers.Default).launch {
            flow.take(2).toList(emissions)
        }
        delay(120)
        // 结果页没有的 key、以及归属没变的下载噪声：都不查库
        signals.emit(MirrorSignal(hitomi1, downloaded = true))
        signals.emit(MirrorSignal(eh1, downloaded = false))
        delay(80)
        assertEquals(1, queried.size)
        // 归属真的变了：只查这一个 key
        signals.emit(MirrorSignal(eh1, downloaded = true))
        job.join()

        assertEquals(listOf(listOf(eh1, eh2), listOf(eh1)), queried)
        assertEquals(2, emissions.size)
        assertEquals(LocalMirrorState(downloaded = true), emissions[1][eh1])
        assertEquals(LocalMirrorState(), emissions[1][eh2])
    }

    @Test
    fun batchesDifferentChangedKeysIntoOneQueryWithinWindow() = runBlocking {
        val signals = MutableSharedFlow<MirrorSignal>(extraBufferCapacity = 8)
        val queried = mutableListOf<List<GalleryKey>>()
        val emissions = mutableListOf<Map<GalleryKey, LocalMirrorState>>()
        val flow = LocalMirror.observeFromSignals(
            keys = listOf(eh1, eh2),
            signals = signals,
            windowMs = 60,
        ) { keys ->
            queried += keys.toList()
            keys.associateWith { LocalMirrorState(favorited = queried.size > 1) }
        }
        val job = CoroutineScope(Dispatchers.Default).launch {
            flow.take(2).toList(emissions)
        }
        delay(120)
        // 两个不同 key 几乎同时变收藏：应在同一窗口内合并成一次查询
        signals.emit(MirrorSignal(eh1))
        signals.emit(MirrorSignal(eh2))
        job.join()

        assertEquals(2, queried.size)
        assertEquals(setOf(eh1, eh2), queried[1].toSet())
        assertTrue(emissions[1][eh1]?.favorited == true)
        assertTrue(emissions[1][eh2]?.favorited == true)
    }

    @Test
    fun signalEmittedDuringInitialQueryIsBufferedNotLost() = runBlocking {
        val signals = MutableSharedFlow<MirrorSignal>(extraBufferCapacity = 8)
        val firstQueryStarted = CompletableDeferred<Unit>()
        val releaseFirstQuery = CompletableDeferred<Unit>()
        var calls = 0
        val flow = LocalMirror.observeFromSignals(
            keys = listOf(eh1),
            signals = signals,
            windowMs = 0,
        ) {
            calls++
            if (calls == 1) {
                firstQueryStarted.complete(Unit)
                releaseFirstQuery.await()
            }
            mapOf(eh1 to LocalMirrorState(favorited = calls > 1))
        }
        val emissions = mutableListOf<Map<GalleryKey, LocalMirrorState>>()
        val job = CoroutineScope(Dispatchers.Default).launch {
            flow.take(2).toList(emissions)
        }
        firstQueryStarted.await()
        // 初始查询还没返回时就来了收藏变化；旧实现要等查询完才订阅，事件会丢
        signals.emit(MirrorSignal(eh1))
        releaseFirstQuery.complete(Unit)
        val finished = withTimeoutOrNull(3_000) {
            job.join()
            true
        } ?: false
        job.cancel()

        assertTrue("初始查询期间的信号不能丢", finished)
        assertEquals(2, emissions.size)
        assertEquals(2, calls)
        assertFalse(emissions[0][eh1]?.favorited ?: true)
        assertTrue(emissions[1][eh1]?.favorited == true)
    }
}
