package com.hippo.ehviewer.ui.screen

import com.hippo.ehviewer.block.AUTO_BLOCK_MAX_PAGES_PER_LOAD
import kotlinx.coroutines.CancellationException

/** E 列表一页的极简结果：Paging 的 key 是下一页 token（普通模式）或页码字符串（TOPLIST）。 */
internal data class ContinuationSlice<T>(
    val items: List<T>,
    val prevKey: String? = null,
    val nextKey: String? = null,
)

internal sealed interface ContinuationOutcome<out T> {
    data class Loaded<T>(val slice: ContinuationSlice<T>, val pagesFetched: Int) : ContinuationOutcome<T>
    data class Exhausted<T>(val slice: ContinuationSlice<T>, val pagesFetched: Int) : ContinuationOutcome<T>

    /** 到单次续取上限仍有下一页；[fromRefresh] 表示由 Refresh 触发，需先让 Paging 看到空页再在 append 处停下。 */
    data class Pending<T>(val nextKey: String, val fromRefresh: Boolean, val pagesFetched: Int) : ContinuationOutcome<T>

    /** Refresh 到上限后自动触发的 append：不发请求，直接进入 append Error 停下来。 */
    data class Gate<T>(val nextKey: String) : ContinuationOutcome<T>

    /** 真实网络/解析错误；[resumeKey] 是失败时正在请求的 key，重试从它开始。 */
    data class Failed<T>(val error: Throwable, val resumeKey: String?, val pagesFetched: Int) : ContinuationOutcome<T>
}

/**
 * E 列表自动屏蔽续取状态机（每个 PagingSource 实例一份）。
 *
 * - 单次 load 最多取 [maxPages] 页（含触发页）；
 * - 空页且仍有 next 才继续，取到可见项或末页立即停；
 * - 到上限记下 `pendingNext`；Refresh 触发时返回 [ContinuationOutcome.Pending] 由调用方交空页给 Paging、
 *   随后的自动 append 命中 [ContinuationOutcome.Gate] 停为 append Error；Append 触发时直接返回 Pending；
 * - `data.retry()` 再次 Append 时从 `pendingNext` 继续；Refresh 重试（上次续取中途失败）也从失败 token 继续；
 * - 成功取到可见项、末页或全新 Refresh 时清空待续状态。
 */
internal class AutoBlockContinuationState<T>(
    private val maxPages: Int = AUTO_BLOCK_MAX_PAGES_PER_LOAD,
) {
    private val lock = Any()
    private var pendingNext: String? = null
    private var gateArmed = false
    private var resumeRefreshOnNextLoad = false

    val pendingKey: String?
        get() = synchronized(lock) { pendingNext }

    suspend fun load(
        fromRefresh: Boolean,
        startKey: String?,
        fetch: suspend (key: String?) -> ContinuationSlice<T>,
    ): ContinuationOutcome<T> {
        var key = startKey
        if (fromRefresh) {
            val resume = synchronized(lock) {
                if (resumeRefreshOnNextLoad && pendingNext != null) {
                    pendingNext
                } else {
                    pendingNext = null
                    gateArmed = false
                    resumeRefreshOnNextLoad = false
                    null
                }
            }
            if (resume != null) key = resume
        } else {
            val gated = synchronized(lock) {
                if (gateArmed && startKey != null && startKey == pendingNext) {
                    gateArmed = false
                    true
                } else {
                    false
                }
            }
            if (gated) {
                return ContinuationOutcome.Gate(synchronized(lock) { pendingNext ?: startKey.orEmpty() })
            }
            val resume = synchronized(lock) { pendingNext }
            if (resume != null) key = resume
        }

        var fetched = 0
        val collected = ArrayList<T>()
        while (true) {
            val slice = try {
                fetch(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                synchronized(lock) {
                    pendingNext = key
                    gateArmed = false
                    // 只有从 Refresh 发起的续取中途失败才让下一次 Refresh 从失败 token 续；
                    // 首次页（key=null）失败没有进度可保留。
                    resumeRefreshOnNextLoad = fromRefresh && key != null
                }
                return ContinuationOutcome.Failed(e, key, fetched)
            }
            fetched++
            if (slice.items.isNotEmpty()) {
                synchronized(lock) {
                    pendingNext = null
                    gateArmed = false
                    resumeRefreshOnNextLoad = false
                }
                collected += slice.items
                return ContinuationOutcome.Loaded(
                    ContinuationSlice(items = collected, prevKey = slice.prevKey, nextKey = slice.nextKey),
                    pagesFetched = fetched,
                )
            }
            val next = slice.nextKey
            if (next == null) {
                synchronized(lock) {
                    pendingNext = null
                    gateArmed = false
                    resumeRefreshOnNextLoad = false
                }
                return ContinuationOutcome.Exhausted(slice, fetched)
            }
            if (fetched >= maxPages) {
                synchronized(lock) {
                    pendingNext = next
                    gateArmed = fromRefresh
                    resumeRefreshOnNextLoad = false
                }
                return ContinuationOutcome.Pending(next, fromRefresh, fetched)
            }
            key = next
        }
    }
}
