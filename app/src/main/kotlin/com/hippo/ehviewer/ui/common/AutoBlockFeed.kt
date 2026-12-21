package com.hippo.ehviewer.ui.common

import com.hippo.ehviewer.block.AutoBlockMatcher
import com.hippo.ehviewer.block.AutoBlockRule

/**
 * 发现列表的自动屏蔽过滤缓存：保留完整原始列表，规则变化只重算可见项，绝不发起网络请求。
 *
 * @param titleOf 条目真实标题（原样、区分大小写）
 * @param tagsOf 条目可用的标签字符串；列表不返回标签的源传空列表
 * @param enabled 为 false 时完全旁路过滤（收藏等不应隐藏的列表）：规则仍可更新，但可见项始终等于原始项
 */
class AutoBlockFeed<T>(
    private val titleOf: (T) -> String,
    private val tagsOf: (T) -> List<String> = { emptyList() },
    private val enabled: Boolean = true,
) {
    var rawItems: List<T> = emptyList()
        private set

    var items: List<T> = emptyList()
        private set

    private var rules: List<AutoBlockRule> = emptyList()

    fun clear() {
        rawItems = emptyList()
        items = emptyList()
    }

    /** 规则变更：用已有原始项重筛，被屏蔽项在删除/修改规则后可恢复显示。 */
    fun updateRules(newRules: List<AutoBlockRule>): List<T> {
        rules = newRules
        items = filter(rawItems, newRules)
        return items
    }

    /** 合并后的原始列表更新：保留完整 raw，按当前规则产出可见项。 */
    fun updateRaw(newRawItems: List<T>): List<T> {
        rawItems = newRawItems
        items = filter(rawItems, rules)
        return items
    }

    /** 新到这一页里有多少可见项（决定是否续载）；不改变缓存。 */
    fun visibleCountIn(incoming: List<T>): Int = if (incoming.isEmpty()) 0 else filter(incoming, rules).size

    /** 新到这一页按当前规则过滤后的项；不改变缓存。 */
    fun visibleIn(incoming: List<T>): List<T> = filter(incoming, rules)

    private fun filter(source: List<T>, activeRules: List<AutoBlockRule>): List<T> = if (!enabled || activeRules.isEmpty()) {
        source
    } else {
        source.filterNot { item ->
            AutoBlockMatcher.matchesAny(activeRules, titleOf(item), tagsOf(item))
        }
    }
}

/** 单次加载路径内，连续遇到全被屏蔽页时最多额外续载的页数（不含触发加载的那一页）。 */
const val AUTO_BLOCK_CONTINUATION_LIMIT = 3

/**
 * 本次新页可见项为 0、源仍有更多且未超出限额时，在同一次加载内继续取下一页。
 * 页数上限防止全部被屏蔽时请求风暴；到达上限仍保留 hasMore 给后续恢复路径。
 */
fun shouldContinueAfterFilteredPage(
    visibleInNewPage: Int,
    hasMore: Boolean,
    continuedPages: Int,
): Boolean = visibleInNewPage == 0 && hasMore && continuedPages < AUTO_BLOCK_CONTINUATION_LIMIT

/**
 * 下拉刷新时是否从当前原始进度继续加载：
 * 当前可见项为空但原始项已有内容，或上次有界续载到上限尚未取完下一页；
 * 两种情况都要求仍有下一页（[hasMore]），而不是回到第一页重来；否则走正常 reload。
 */
fun shouldContinueFromCurrentList(
    visibleCount: Int,
    rawCount: Int,
    hasMore: Boolean,
    continuationPending: Boolean = false,
): Boolean = hasMore && (continuationPending || (visibleCount == 0 && rawCount > 0))
