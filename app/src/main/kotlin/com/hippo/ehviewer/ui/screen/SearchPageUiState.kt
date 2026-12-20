package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.dao.SearchDao
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.ui.screen.research.SearchFilterOptions

/** 历史搜索折叠前显示的条数。 */
const val SEARCH_HISTORY_PREVIEW = 9

/** 搜索页历史列表一次加载的条数：全部，避免列表/展开计数被截断后与清空范围不一致。 */
const val SEARCH_HISTORY_LOAD_LIMIT = Int.MAX_VALUE

/**
 * 搜索页和设置隐私页共用的历史读取口径：加载全部去重搜索词。
 *
 * 搜索页历史列表、「展开全部 N 条」和「清空」确认框的「共 N 条」都基于这一份数据，
 * 对应 DAO.clear() 清除的全部搜索历史。之前只取最近 60 条，确认框按最多 60 条显示，
 * 实际却清掉整表，超过 60 条时文案与清除范围不一致。
 */
suspend fun SearchDao.loadSearchHistory(): List<String> = list(SEARCH_HISTORY_LOAD_LIMIT)

/**
 * 清空确认框显示的条数：加载到的全部搜索历史条数（按去重后的搜索词计，与页面列表同口径）。
 * 清空不受搜索框当前关键词影响，所以这里也不看关键词。
 */
fun searchHistoryClearCount(history: List<String>): Int = history.size

/** 搜索页当前目标的筛选表单（全部源时不使用）。 */
data class SearchFilterValues(
    val sort: String = "",
    val language: String = "",
    val categories: Set<String> = emptySet(),
    val minStars: Int = 0,
    val pagesFrom: String = "",
    val pagesTo: String = "",
    val includeDeleted: Boolean = false,
)

/**
 * 搜索页本次进入期间的唯一状态：当前目标 + 每个源各自的筛选。
 *
 * 只记「用户在这个搜索页里改过什么」；query 另存。切目标、切去「全部源」再回来
 * 都不会重置其它源，也不把筛选带给「全部源」。
 */
data class SearchPageFormState(
    val targetSiteKey: String? = null,
    val filtersByTarget: Map<String, SearchFilterValues> = emptyMap(),
) {
    val currentFilters: SearchFilterValues
        get() = targetSiteKey?.let { filtersByTarget[it] } ?: SearchFilterValues()

    fun selectTarget(siteKey: String?): SearchPageFormState = if (siteKey == targetSiteKey) this else copy(targetSiteKey = siteKey)

    fun updateCurrentFilters(transform: (SearchFilterValues) -> SearchFilterValues): SearchPageFormState {
        val key = targetSiteKey ?: return this
        return copy(filtersByTarget = filtersByTarget + (key to transform(currentFilters)))
    }

    fun resetCurrentFilters(): SearchPageFormState {
        val key = targetSiteKey ?: return this
        return copy(filtersByTarget = filtersByTarget + (key to SearchFilterValues()))
    }
}

/** 用 [initialTargetSiteKey] 与初始筛选建立表单；全部源不保存筛选。 */
fun initialSearchPageFormState(
    initialTargetSiteKey: String?,
    initialFilters: SearchFilterValues,
): SearchPageFormState {
    val key = initialTargetSiteKey?.takeIf { it.isNotBlank() }
    return SearchPageFormState(
        targetSiteKey = key,
        filtersByTarget = if (key == null) emptyMap() else mapOf(key to initialFilters),
    )
}

/**
 * 真正带给后端的筛选：只保留当前目标支持的项。
 *
 * 表单里仍保存目标自己的值（切回可恢复），但「全部源」和当前源不支持的项
 * 不显示、也不参与搜索。
 */
fun effectiveSearchFilters(siteKey: String?, filters: SearchFilterValues): SearchFilterValues {
    if (siteKey == null) return SearchFilterValues()
    val sortSupported = SearchFilterOptions.sortOf(siteKey).isNotEmpty()
    val languageSupported = SearchFilterOptions.languagesOf(siteKey).isNotEmpty()
    val advancedSupported = supportsAdvancedFilters(siteKey)
    return SearchFilterValues(
        sort = if (sortSupported) filters.sort else "",
        language = if (languageSupported) filters.language else "",
        categories = if (advancedSupported) filters.categories else emptySet(),
        minStars = if (advancedSupported) filters.minStars else 0,
        pagesFrom = if (advancedSupported) filters.pagesFrom else "",
        pagesTo = if (advancedSupported) filters.pagesTo else "",
        includeDeleted = advancedSupported && filters.includeDeleted,
    )
}

/** 只有 E 站有分类 / 最低星级 / 页数 / 浏览已删除这些高级筛选项。 */
fun supportsAdvancedFilters(siteKey: String?): Boolean = siteKey == SiteKey.EH

/**
 * 「高级筛选 · N」里的 N：每个选中的高级项各算 1；页数范围按已填的上下界各算 1。
 */
fun advancedFilterCount(siteKey: String?, filters: SearchFilterValues): Int {
    if (!supportsAdvancedFilters(siteKey)) return 0
    val knownCategories = SearchFilterOptions.ehCategories.mapTo(HashSet()) { it.second }
    var count = filters.categories.count { it in knownCategories }
    if (filters.minStars > 0) count++
    if (filters.pagesFrom.isNotBlank()) count++
    if (filters.pagesTo.isNotBlank()) count++
    if (filters.includeDeleted) count++
    return count
}

/** 当前目标有效筛选里是否有任何一项（决定「重置」是否出现）。 */
fun SearchFilterValues.hasActiveFilters(siteKey: String?): Boolean {
    val effective = effectiveSearchFilters(siteKey, this)
    return effective.sort.isNotBlank() || effective.language.isNotBlank() ||
        advancedFilterCount(siteKey, effective) > 0
}

fun visibleSearchHistory(history: List<String>, expanded: Boolean): List<String> = if (expanded) history else history.take(SEARCH_HISTORY_PREVIEW)

fun removeSearchHistoryAt(history: List<String>, index: Int): List<String> = history.toMutableList().apply {
    if (index in indices) removeAt(index)
}

/** 撤销删除时按原下标插回；超出范围时夹到末尾。 */
fun restoreSearchHistoryAt(history: List<String>, index: Int, query: String): List<String> = history.toMutableList().apply {
    add(index.coerceIn(0, size), query)
}
