package com.hippo.ehviewer.ui.screen.category

import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.picacg.PicacgRepository

/**
 * 分类页的六源数据入口。
 *
 * 由 UI 调 [load] 拿分组标签；数据源由渔夫的分支补全（E 站 / nhentai / hitomi / 绅士 / 哔咔 / 禁漫）。
 * 目前先接仓库里现成能拿的：禁漫内置分类、哔咔 `/categories`（需登录）。
 * 其余源暂时返回空数据（页面显示「这个源还没有分类」），等渔夫的六源 provider 合入后再替换。
 */
object CategoryRepository {
    suspend fun load(site: Int): CategoryPageData = when (site) {
        Sites.JM -> CategoryPageData(
            groups = listOf(
                CategoryGroup(
                    title = "分类",
                    tags = JmApi.categories.drop(1).map { (label) -> CategoryTag(label = label) },
                ),
            ),
        )
        Sites.PICACG -> if (!PicacgRepository.signedIn()) {
            CategoryPageData(requiresLogin = true)
        } else {
            val categories = PicacgRepository.source().categories()
            CategoryPageData(
                groups = if (categories.isEmpty()) {
                    emptyList()
                } else {
                    listOf(CategoryGroup(title = "分类", tags = categories.map { CategoryTag(label = it) }))
                },
            )
        }
        else -> CategoryPageData()
    }
}
