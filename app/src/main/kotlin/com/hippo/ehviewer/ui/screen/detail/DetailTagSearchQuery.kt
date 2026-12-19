package com.hippo.ehviewer.ui.screen.detail

import com.ehviewer.core.model.SiteKey

/** 详情页标签/作者 → 统一结果页的参数：query 交给 QueryMapping，displayQuery 只负责标题干净展示。 */
data class DetailTagSearchQuery(
    val query: String,
    val displayQuery: String,
)

/**
 * 按当前源构造统一结果页查询：
 * - hitomi：`namespace:name`（空 namespace 回落 `tag:`），命中其命名空间索引；
 * - nhentai：`type:name` 原样保留（tag/artist/parody/character/group/category/language
 *   都是 v2 原生命名空间，不加引号）；只有 namespace 为空才退回裸 name；
 * - 绅士漫画 / 禁漫 / 哔咔：只有关键词搜索，裸 name 即可。
 * 空 name 返回空 query/displayQuery，调用方据此不发起搜索，避免生成 `tag:`、`artist:`。
 */
internal fun detailTagSearchQuery(site: String, namespace: String?, name: String): DetailTagSearchQuery {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return DetailTagSearchQuery(query = "", displayQuery = "")
    val cleanNamespace = namespace?.trim().orEmpty()
    return when (site) {
        SiteKey.HITOMI -> DetailTagSearchQuery(
            query = if (cleanNamespace.isEmpty()) "tag:$cleanName" else "$cleanNamespace:$cleanName",
            displayQuery = cleanName,
        )
        SiteKey.NHENTAI -> DetailTagSearchQuery(
            query = if (cleanNamespace.isEmpty()) cleanName else "$cleanNamespace:$cleanName",
            displayQuery = cleanName,
        )
        else -> DetailTagSearchQuery(query = cleanName, displayQuery = cleanName)
    }
}
