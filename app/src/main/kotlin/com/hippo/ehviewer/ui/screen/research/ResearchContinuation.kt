package com.hippo.ehviewer.ui.screen.research

import com.hippo.ehviewer.block.AUTO_BLOCK_MAX_PAGES_PER_LOAD
import com.hippo.ehviewer.block.AutoBlockRule
import com.hippo.ehviewer.block.filterAutoBlocked
import com.hippo.ehviewer.jm.JmApi

/** 一次统一搜索加载（最多 4 页续取）的结果；游标对应最后实际取到的页。 */
internal data class ResearchContinuationResult(
    val items: List<ResearchItem>,
    val page: Int,
    val hasMore: Boolean,
    val nextUrl: String?,
    val pendingContinuation: Boolean,
)

/**
 * 统一搜索单次加载：本页过滤后为空且还有下一页时自动续取，最多 [maxPages] 页（含触发页）。
 * 中途取到可见项或到末页即停；到上限仍为空且 hasMore 时记 [ResearchContinuationResult.pendingContinuation]，
 * 由 UI 展示显式「继续加载」入口，不无界自动追页。
 */
internal suspend fun fetchResearchWithContinuation(
    startPage: Int,
    startNextUrl: String?,
    maxPages: Int = AUTO_BLOCK_MAX_PAGES_PER_LOAD,
    fetch: suspend (page: Int, nextUrl: String?) -> SourceSearchPage,
): ResearchContinuationResult {
    require(maxPages >= 1)
    var page = startPage
    var nextUrl = startNextUrl
    var fetched = 0
    var pending = false
    val accumulated = ArrayList<ResearchItem>()
    var last: SourceSearchPage? = null
    while (true) {
        val result = fetch(page, nextUrl)
        last = result
        fetched++
        accumulated += result.items
        if (result.items.isNotEmpty() || !result.hasMore) break
        if (fetched >= maxPages) {
            pending = true
            break
        }
        page += 1
        nextUrl = result.nextUrl
    }
    val lastResult = last ?: error("continuation fetch must run at least once")
    return ResearchContinuationResult(
        items = accumulated,
        page = page,
        hasMore = if (pending) true else lastResult.hasMore,
        nextUrl = lastResult.nextUrl,
        pendingContinuation = pending,
    )
}

/** 禁漫单次加载续取结果（1 基页码）。 */
internal data class JmContinuationResult(
    val items: List<JmApi.AlbumItem>,
    val page: Int,
    val rawLoaded: Int,
    val hasMore: Boolean,
    val pendingContinuation: Boolean,
)

/**
 * 禁漫按页续取（标题过滤；禁漫列表无标签，标签规则不命中）。
 * `rawLoaded` 统计过滤前原始条数；只有原始还有更多时才续取。其余有界/待继续语义同上。
 */
internal suspend fun fetchJmWithContinuation(
    startPage: Int,
    alreadyRawLoaded: Int,
    rules: List<AutoBlockRule>,
    maxPages: Int = AUTO_BLOCK_MAX_PAGES_PER_LOAD,
    fetch: suspend (page: Int) -> JmApi.Page,
): JmContinuationResult {
    require(maxPages >= 1)
    var page = startPage
    var rawLoaded = alreadyRawLoaded
    var fetched = 0
    var pending = false
    var last: JmApi.Page? = null
    val visible = ArrayList<JmApi.AlbumItem>()
    while (true) {
        val result = fetch(page)
        last = result
        fetched++
        rawLoaded += result.content.size
        val visibleHere = filterAutoBlocked(
            result.content,
            rules,
            title = { it.name },
            tags = { emptyList() },
        )
        visible += visibleHere
        val hasMoreRaw = result.content.isNotEmpty() && rawLoaded < result.total
        if (visibleHere.isNotEmpty() || !hasMoreRaw) break
        if (fetched >= maxPages) {
            pending = true
            break
        }
        page += 1
    }
    val lastResult = last ?: error("jm continuation fetch must run at least once")
    val hasMore = if (pending) {
        true
    } else {
        lastResult.content.isNotEmpty() && rawLoaded < lastResult.total
    }
    return JmContinuationResult(
        items = visible,
        page = page,
        rawLoaded = rawLoaded,
        hasMore = hasMore,
        pendingContinuation = pending,
    )
}
