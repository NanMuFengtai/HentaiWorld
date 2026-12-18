package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.jm.JmSearchCode

/**
 * 搜索页提交后的去向（纯函数算出来，单测锁规则）。
 *
 * 规则（用户 12-17 在北旧群的反馈）：
 * - `jm` 前缀的编号（`jm1363528` / `JM 1363528`）：无论目标源是什么都直达禁漫详情；
 * - 目标是禁漫时，纯数字编号（`1363528`）也直达详情，不再把编号当关键词搜出「没有内容」；
 * - 目标是「全部源」时，纯数字照常进全源结果页（禁漫分段按编号出卡，E 站按自己编号搜）；
 * - 其它单源仍走原来的单源结果页。
 */
sealed interface SearchSubmitRoute {
    /** 编号直达禁漫详情。 */
    data class JmDetail(val albumId: Long) : SearchSubmitRoute

    /** 全部源结果页（按源分段）。 */
    data class AllSources(val query: String) : SearchSubmitRoute

    /** 禁漫单源关键词搜索：进禁漫列表页。 */
    data class JmList(val query: String, val order: String) : SearchSubmitRoute

    /** 其它单源搜索：进单源结果页。 */
    data class SingleSource(val query: String) : SearchSubmitRoute
}

/** [targetSiteKey] 为 `null` 表示「全部源」。空白查询返回 `null`，提交忽略。 */
fun resolveSearchSubmit(rawQuery: String, targetSiteKey: String?, order: String = ""): SearchSubmitRoute? {
    val query = rawQuery.trim()
    if (query.isEmpty()) return null
    val code = JmSearchCode.parse(query)
    if (code != null && (code.explicit || targetSiteKey == SiteKey.JM)) {
        return SearchSubmitRoute.JmDetail(code.albumId)
    }
    return when (targetSiteKey) {
        null -> SearchSubmitRoute.AllSources(query)
        SiteKey.JM -> SearchSubmitRoute.JmList(query, order)
        else -> SearchSubmitRoute.SingleSource(query)
    }
}

/**
 * 从列表页顶栏搜索条进独立搜索页时要带过去的当前状态。
 *
 * 以前从禁漫列表点搜索条会原地展开旧搜索栏（一套旧建议样式 + 源标签），
 * 现在统一进独立搜索页，查询词、目标源、排序原样带过去，不回落成「全部源/空查询」。
 */
data class SearchPagePrefill(val query: String, val targetSiteKey: String?, val sort: String)

fun jmListSearchPrefill(query: String, order: String): SearchPagePrefill = SearchPagePrefill(query.trim(), SiteKey.JM, order)

/** 搜索页这一份表单状态（关键词、目标、排序、筛选项）。 */
data class SearchPageMemoryState(
    val query: String = "",
    val targetSiteKey: String? = null,
    val sort: String = "",
    val language: String = "",
    val categories: Set<String> = emptySet(),
    val minStars: Int = 0,
    val pagesFrom: String = "",
    val pagesTo: String = "",
    val includeDeleted: Boolean = false,
)

/** 结果页点标题进编辑态：关键词没改就返回原结果，不发请求。 */
fun isUnchangedEditedQuery(originalQuery: String, editedQuery: String): Boolean = originalQuery.trim() == editedQuery.trim()

/**
 * 提交过的搜索状态（进程内）。
 *
 * 用户 12-17：搜过一次之后再点搜索栏，会跳回空白的目标/排序页；
 * 从这里回填上次的关键词、目标和排序，保持当前搜索状态。
 */
object SearchPageMemory {
    var last: SearchPageMemoryState? = null
}

/**
 * 进搜索页时用哪份初始状态：
 * - 明确带了入参（禁漫列表的搜索栏会带查询/目标禁漫/排序）：以入参为准；
 * - 没带入参（主页顶栏点搜索栏）：回填上一次提交的状态；还没搜过才给空白默认。
 */
fun initialSearchPageState(
    initialQuery: String,
    initialTarget: String,
    initialSort: String,
    last: SearchPageMemoryState?,
    initialLanguage: String = "",
    initialCategories: Set<String> = emptySet(),
    initialMinStars: Int = 0,
    initialPagesFrom: String = "",
    initialPagesTo: String = "",
    initialIncludeDeleted: Boolean = false,
): SearchPageMemoryState {
    val explicit = initialQuery.isNotBlank() || initialTarget.isNotBlank() || initialSort.isNotBlank() ||
        initialLanguage.isNotBlank() || initialCategories.isNotEmpty() || initialMinStars > 0 ||
        initialPagesFrom.isNotBlank() || initialPagesTo.isNotBlank() || initialIncludeDeleted
    if (explicit) {
        return SearchPageMemoryState(
            query = initialQuery,
            targetSiteKey = initialTarget.ifBlank { null },
            sort = initialSort,
            language = initialLanguage,
            categories = initialCategories,
            minStars = initialMinStars,
            pagesFrom = initialPagesFrom,
            pagesTo = initialPagesTo,
            includeDeleted = initialIncludeDeleted,
        )
    }
    return last ?: SearchPageMemoryState()
}
