package com.hippo.ehviewer.jm

/**
 * 搜索框里可识别出来的禁漫本子编号。
 *
 * [explicit] = 带 `jm` 前缀（`jm1363528` / `JM 1363528`）：不管在哪个目标源下搜都算禁漫编号；
 * 不带前缀的纯数字只在禁漫单源（或在「全部源」的禁漫分段里）才当编号。
 */
data class JmCodeHit(val albumId: Long, val explicit: Boolean)

/**
 * 禁漫编号解析（纯函数，单测覆盖）。
 *
 * 三个入口共用这一份口径：
 * - 搜索页提交（SearchPageScreen）：`jm` 前缀无论目标源直达详情；目标是禁漫时纯数字也直达；
 * - 独立禁漫列表的搜索条：点进去就是搜索页（目标预选禁漫），不再原地展开旧搜索栏；
 * - 「全部源」的禁漫分段：编号先按专辑 id 查详情，查不到再回退普通关键词搜索。
 */
object JmSearchCode {

    /** 「jm1233797」「JM 1233797」「jm 001363528」。1～9 位，允许前导零。 */
    private val EXPLICIT = Regex("""(?i)^\s*jm\s*0*(\d{1,9})\s*$""")

    /** 不带前缀的纯数字：和原禁漫搜索条一个口径（1～9 位，允许前导零）。 */
    private val BARE = Regex("""^\s*0*(\d{1,9})\s*$""")

    /** 「全部源」里把纯数字当禁漫编号的最短长度；5～9 位，和 [BARE] 的上限一致。 */
    private const val MIN_BARE_UNIFIED_DIGITS = 5
    private const val MAX_UNIFIED_DIGITS = 9

    /** 解析某个搜索词是不是（或像不像）禁漫编号；`null` 表示不是编号，走普通搜索。 */
    fun parse(text: String): JmCodeHit? {
        val t = text.trim()
        if (t.isEmpty()) return null
        EXPLICIT.matchEntire(t)?.let { m ->
            val id = m.groupValues[1].toLongOrNull() ?: return null
            return if (id > 0) JmCodeHit(id, explicit = true) else null
        }
        BARE.matchEntire(t)?.let { m ->
            val id = m.groupValues[1].toLongOrNull() ?: return null
            return if (id > 0) JmCodeHit(id, explicit = false) else null
        }
        return null
    }

    /**
     * 「全部源」结果里禁漫那一段要不要按编号直接查专辑。
     *
     * 带 `jm` 前缀一律查；纯数字至少 5 位才查（避免把年份/短词当编号）。
     * 查不到时调用方要回退普通关键词搜索，不能硬判「没找到」。
     */
    fun albumIdForUnifiedSearch(text: String): Long? {
        val t = text.trim()
        if (t.isEmpty()) return null
        EXPLICIT.matchEntire(t)?.let { m ->
            return m.groupValues[1].toLongOrNull()?.takeIf { it > 0 }
        }
        // 先吃掉前导零，再按有效数字 5～9 位判定：`0001363528` 是 1363528，不能因为总长 10 被拒。
        val m = BARE.matchEntire(t) ?: return null
        val digits = m.groupValues[1]
        if (digits.length !in MIN_BARE_UNIFIED_DIGITS..MAX_UNIFIED_DIGITS) return null
        return digits.toLongOrNull()?.takeIf { it > 0 }
    }
}
