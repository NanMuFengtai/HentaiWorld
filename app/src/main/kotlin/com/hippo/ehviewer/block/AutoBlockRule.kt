package com.hippo.ehviewer.block

import kotlinx.serialization.Serializable

/**
 * 自动屏蔽规则。
 *
 * [keyword] 区分大小写；[matchTitle] 按标题包含匹配，[matchTag] 按标签整条精确匹配。
 * 两个开关都开表示标题或标签任一命中即屏蔽；存储时会丢弃空白关键字和两个开关都关的规则。
 */
@Serializable
data class AutoBlockRule(
    val keyword: String,
    val matchTitle: Boolean,
    val matchTag: Boolean,
)
