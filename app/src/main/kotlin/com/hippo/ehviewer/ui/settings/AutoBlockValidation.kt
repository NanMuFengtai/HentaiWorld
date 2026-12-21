package com.hippo.ehviewer.ui.settings

import com.hippo.ehviewer.block.AutoBlockRule
import kotlinx.coroutines.CancellationException

internal const val AUTO_BLOCK_KEYWORD_MAX_LENGTH = 80

internal enum class AutoBlockDraftError {
    Blank,
    NoCondition,
    TooLong,
    Duplicate,
}

/**
 * 自动屏蔽弹窗的纯校验：顺序与规格一致（空白 → 未选条件 → 过长 → 重复）。
 * 重复按 trim 后完全相同、区分大小写判断；编辑时排除自身。
 */
internal fun validateAutoBlockDraft(
    keyword: String,
    matchTitle: Boolean,
    matchTag: Boolean,
    existingRules: List<AutoBlockRule>,
    editingIndex: Int? = null,
): AutoBlockDraftError? {
    val trimmed = keyword.trim()
    if (trimmed.isEmpty()) return AutoBlockDraftError.Blank
    if (!matchTitle && !matchTag) return AutoBlockDraftError.NoCondition
    if (trimmed.length > AUTO_BLOCK_KEYWORD_MAX_LENGTH) return AutoBlockDraftError.TooLong
    if (existingRules.withIndex().any { (index, rule) ->
            index != editingIndex && rule.keyword.trim() == trimmed
        }
    ) {
        return AutoBlockDraftError.Duplicate
    }
    return null
}

/**
 * 把通过校验的草稿写入规则列表：关键字只做首尾 trim（内部空格保留），
 * 新规则追加末尾，编辑时原位替换。
 */
internal fun buildAutoBlockRules(
    existingRules: List<AutoBlockRule>,
    keyword: String,
    matchTitle: Boolean,
    matchTag: Boolean,
    editingIndex: Int? = null,
): List<AutoBlockRule> {
    val rule = AutoBlockRule(
        keyword = keyword.trim(),
        matchTitle = matchTitle,
        matchTag = matchTag,
    )
    if (editingIndex != null && editingIndex in existingRules.indices) {
        return existingRules.toMutableList().also { it[editingIndex] = rule }
    }
    return existingRules + rule
}

internal enum class AutoBlockWriteOutcome {
    Success,
    Failure,
}

/**
 * 执行一次自动屏蔽规则写入：成功/失败以结果返回，便于弹窗复位保存态并显示内联错误；
 * 取消异常必须继续抛出，不能当成保存失败。
 */
internal suspend fun runAutoBlockWrite(
    write: suspend () -> Unit,
    onFailure: (Throwable) -> Unit = {},
): AutoBlockWriteOutcome = try {
    write()
    AutoBlockWriteOutcome.Success
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    onFailure(e)
    AutoBlockWriteOutcome.Failure
}
