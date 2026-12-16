package com.hippo.ehviewer.ui.screen.category

/**
 * 分类页的数据模型（皮匠 CATEGORY-PAGE §2；渔夫的数据层按这个形状填）。
 *
 * 页面只按 [CategoryGroup] 给的顺序原样渲染，不重排、不编造标签。
 */
data class CategoryTag(
    /** 标签显示文字。 */
    val label: String,
    /**
     * 点击后送进该源结果页的查询串：E 站可以是 `female:...` / `tag:...`，
     * 其它源按各自搜索语法传原文。默认等于 [label]。
     */
    val query: String = label,
)

/** 一个分组（标题 + 标签）。tags 为空的分组页面整块不渲染。 */
data class CategoryGroup(
    val title: String,
    val tags: List<CategoryTag>,
)

/** 可选的快捷入口（排行榜 / 推荐等）；源不提供就不传、页面不渲染。 */
data class CategoryShortcut(
    val label: String,
    val query: String = label,
)

/** 一个源的分类数据。 */
data class CategoryPageData(
    val groups: List<CategoryGroup> = emptyList(),
    val shortcuts: List<CategoryShortcut> = emptyList(),
    /** 源需要登录才有分类（哔咔等）：页面显示「去登录」而不是空态。 */
    val requiresLogin: Boolean = false,
)
