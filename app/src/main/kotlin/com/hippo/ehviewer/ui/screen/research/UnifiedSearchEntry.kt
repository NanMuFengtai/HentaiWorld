package com.hippo.ehviewer.ui.screen.research

import com.hippo.ehviewer.jm.JmSearchCode
import com.hippo.ehviewer.ui.destinations.JmDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.screen.jm.JmDetailArgs
import com.hippo.ehviewer.ui.screen.wrapTagKeyword
import com.hippo.ehviewer.util.AppLog
import com.hippo.ehviewer.util.LogPolicy
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

private const val TAG = "UnifiedSearch"

/**
 * 所有入口共用的一条：搜一个词就去「全部源」结果页（用户 12-12 定的口径：
 * 点搜索就行，不用先挑站）。[origin] 只是结果页里默认高亮哪个源，不限制搜索范围。
 */
fun DestinationsNavigator.openUnifiedSearch(origin: String, query: String) {
    val text = query.trim()
    if (text.isEmpty()) return
    val jmCode = JmSearchCode.parse(text)
    if (jmCode?.explicit == true) {
        // 「无论什么情况下打出 jmxxxxx 码都直达那本」：各列表页自己的搜索条都汇到这条
        AppLog.i(TAG, "open jm detail origin=$origin query=${LogPolicy.digest(text)}")
        navigate(JmDetailScreenDestination(JmDetailArgs(jmCode.albumId)))
        return
    }
    AppLog.i(TAG, "open origin=$origin query=${LogPolicy.digest(text)}")
    navigate(SourceResearchScreenDestination(source = origin, query = text))
}

/**
 * E-Hentai 详情标签（`parody:blue archive`）→ 统一搜索页的 E-Hentai 精确标签查询
 * （`parody:"blue archive$"`）。其它源由 QueryMapping 再按各自语法降级。
 */
internal fun tagSearchQuery(tag: String): String {
    val trimmed = tag.trim()
    if (trimmed.isEmpty()) return ""
    return wrapTagKeyword(trimmed)
}

/** 结果页标题/空态展示用的干净标签文字（如 `blue archive`），不露命名空间、引号和 `$`。 */
internal fun tagDisplayText(tag: String): String {
    val raw = tag.trim()
    if (raw.isEmpty()) return ""
    val value = raw.substringAfter(':', raw).trim()
    val cleaned = value.removeSurrounding("\"").removeSuffix("$").trim().replace('_', ' ')
    return cleaned.ifBlank { raw }
}
