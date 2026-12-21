package com.hippo.ehviewer.ui.screen.research

/** 一个源在当前搜索里的展示阶段（纯状态，界面和单测共用）。 */
enum class SourcePhase {
    /** 还没有任何结果，正在请求第一页。 */
    LoadingFirst,

    /** 已有结果（后续分页可能仍在加载或失败）。 */
    Results,

    /** 查询语法或编号不属于这个源。 */
    Unsupported,

    /** 请求成功但这一页没有结果。 */
    NotFound,

    /** 第一页请求失败，没有可展示的结果。 */
    FailedFirst,
}

enum class ResultsSummary {
    None,
    Found,
    FoundStillSearching,
    NoMatch,
    AllUnsupported,
}

data class FoldedCounts(
    val unsupported: Int = 0,
    val notFound: Int = 0,
    val failed: Int = 0,
) {
    val total: Int get() = unsupported + notFound + failed
    val hasAny: Boolean get() = total > 0
}

fun sourcePhase(
    hasItems: Boolean,
    loading: Boolean,
    loaded: Boolean,
    firstError: String?,
    canSearch: Boolean,
    /** 该源本页被自动屏蔽滤空但仍有下一页、等用户显式继续：算主区，不归未找到/折叠。 */
    pendingContinuation: Boolean = false,
): SourcePhase = when {
    !canSearch -> SourcePhase.Unsupported
    hasItems || pendingContinuation -> SourcePhase.Results
    firstError != null -> SourcePhase.FailedFirst
    loading || !loaded -> SourcePhase.LoadingFirst
    else -> SourcePhase.NotFound
}

fun isMainSection(phase: SourcePhase): Boolean = phase == SourcePhase.Results || phase == SourcePhase.LoadingFirst

fun isFoldedSection(phase: SourcePhase): Boolean = phase == SourcePhase.Unsupported || phase == SourcePhase.NotFound || phase == SourcePhase.FailedFirst

fun foldedCounts(phases: List<SourcePhase>): FoldedCounts {
    var unsupported = 0
    var notFound = 0
    var failed = 0
    phases.forEach { phase ->
        when (phase) {
            SourcePhase.Unsupported -> unsupported++
            SourcePhase.NotFound -> notFound++
            SourcePhase.FailedFirst -> failed++
            SourcePhase.LoadingFirst, SourcePhase.Results -> Unit
        }
    }
    return FoldedCounts(unsupported, notFound, failed)
}

fun allSourcesUnsupported(phases: List<SourcePhase>): Boolean = phases.isNotEmpty() && phases.all { it == SourcePhase.Unsupported }

fun showAllSourcesEmptyState(
    phases: List<SourcePhase>,
    totalResults: Int,
    anyLoading: Boolean,
): Boolean = totalResults <= 0 && !anyLoading && phases.none(::isMainSection)

fun resultsSummary(totalResults: Int, anyLoading: Boolean, allUnsupported: Boolean): ResultsSummary = when {
    allUnsupported && totalResults <= 0 -> ResultsSummary.AllUnsupported
    totalResults <= 0 -> if (anyLoading) ResultsSummary.None else ResultsSummary.NoMatch
    anyLoading -> ResultsSummary.FoundStillSearching
    else -> ResultsSummary.Found
}

/** 第一页请求失败进 firstError，追加页失败进 pageError；两者不能互相覆盖。 */
fun errorIsFirstPage(reset: Boolean): Boolean = reset

/** 自动翻页只在没有分页错误时触发；分页失败要等用户点「重试本页」。 */
fun shouldAutoLoadMore(
    loaded: Boolean,
    loading: Boolean,
    hasMore: Boolean,
    pageError: String?,
    canSearch: Boolean,
    /** 自动屏蔽续取到上限后等待用户显式点「继续加载」，滚动到底不得再自动请求。 */
    pendingContinuation: Boolean = false,
): Boolean = loaded && !loading && hasMore && pageError == null && canSearch && !pendingContinuation

fun shouldRetryFailedPage(
    loaded: Boolean,
    loading: Boolean,
    hasItems: Boolean,
    pageError: String?,
): Boolean = loaded && !loading && hasItems && pageError != null

/** 切回一个源时只有从没请求过才自动拉一页，已有状态（含失败）原样保留。 */
fun shouldLoadOnSwitch(mappingExists: Boolean, loading: Boolean): Boolean = !mappingExists && !loading

/**
 * 「全部源」顶栏刷新时是否要重拉禁漫首屏：
 * 首屏失败、从没请求过，或编号查专辑本身异常失败（关键词回退可能为空，但用户需要能重试编号）。
 * 正常关键词搜索的空结果（attempted=true、firstError=null、albumLookupFailed=false）保持不动。
 */
fun shouldRetryJmOnAllRetry(
    firstError: String?,
    attempted: Boolean,
    albumLookupFailed: Boolean,
): Boolean = firstError != null || !attempted || albumLookupFailed
