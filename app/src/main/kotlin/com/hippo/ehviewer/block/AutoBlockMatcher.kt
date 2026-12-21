package com.hippo.ehviewer.block

import com.ehviewer.core.source.SourceTag

/**
 * 自动屏蔽匹配器：纯函数、不读设置、不联网。
 *
 * - 关键字区分大小写，不用正则；标题是 literal substring；
 * - 规则带命名空间（第一个冒号且冒号前非空）时，标签的 namespace 与 name 都必须精确相等；
 * - 规则不带命名空间时，匹配任意命名空间的同名标签（整条 name 精确，区分大小写）。
 */
object AutoBlockMatcher {
    fun matches(rule: AutoBlockRule, title: String, tags: List<String>): Boolean {
        if (rule.keyword.isBlank() || (!rule.matchTitle && !rule.matchTag)) return false
        if (rule.matchTitle && title.contains(rule.keyword)) return true
        if (!rule.matchTag) return false

        val (ruleNamespace, ruleName) = splitTag(rule.keyword)
        for (tag in tags) {
            val (tagNamespace, tagName) = splitTag(tag)
            if (ruleNamespace != null) {
                if (tagNamespace == ruleNamespace && tagName == ruleName) return true
            } else if (tagName == ruleName) {
                return true
            }
        }
        return false
    }

    fun matchesAny(rules: List<AutoBlockRule>, title: String, tags: List<String>): Boolean = rules.any { matches(it, title, tags) }

    fun tagStrings(tags: List<SourceTag>): List<String> = tags.map { tag ->
        if (tag.namespace.isEmpty()) tag.name else "${tag.namespace}:${tag.name}"
    }

    /** 返回（namespace, name）；第一个冒号前为空或没有冒号都算没有命名空间。 */
    private fun splitTag(text: String): Pair<String?, String> {
        val colon = text.indexOf(':')
        return if (colon > 0) text.substring(0, colon) to text.substring(colon + 1) else null to text
    }
}

/**
 * 发现列表通用过滤：规则为空直接原样返回；否则按标题/标签提取器判定，保持原顺序和去重结果。
 */
internal fun <T> filterAutoBlocked(
    items: List<T>,
    rules: List<AutoBlockRule>,
    title: (T) -> String,
    tags: (T) -> List<String>,
): List<T> = if (rules.isEmpty()) {
    items
} else {
    items.filterNot { item ->
        AutoBlockMatcher.matchesAny(rules, title(item), tags(item))
    }
}
