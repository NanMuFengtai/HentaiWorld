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
 * - nhentai：`type:name`（tag/artist/parody/character/group 会被 QueryMapping 降级成关键词）；
 *   category 与 language 直接给裸 name，避免被当成 E 站筛选语法或 language 过滤；
 * - 绅士漫画 / 禁漫 / 哔咔：只有关键词搜索，裸 name 即可。
 */
internal fun detailTagSearchQuery(site: String, namespace: String?, name: String): DetailTagSearchQuery {
    val cleanName = name.trim()
    val cleanNamespace = namespace?.trim().orEmpty()
    return when (site) {
        SiteKey.HITOMI -> DetailTagSearchQuery(
            query = if (cleanNamespace.isEmpty()) "tag:$cleanName" else "$cleanNamespace:$cleanName",
            displayQuery = cleanName,
        )
        SiteKey.NHENTAI -> DetailTagSearchQuery(
            query = if (
                cleanNamespace.isEmpty() ||
                cleanNamespace == "category" ||
                cleanNamespace == "language"
            ) {
                cleanName
            } else {
                "$cleanNamespace:$cleanName"
            },
            displayQuery = cleanName,
        )
        else -> DetailTagSearchQuery(query = cleanName, displayQuery = cleanName)
    }
}
