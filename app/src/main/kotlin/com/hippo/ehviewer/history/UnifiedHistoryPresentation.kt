package com.hippo.ehviewer.history

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class HistoryTimeGroup {
    TODAY,
    YESTERDAY,
    RECENT_SEVEN_DAYS,
    EARLIER,
}

data class HistoryGroupSection(
    val group: HistoryTimeGroup,
    val entries: List<UnifiedHistoryEntry>,
)

data class HistoryProgressInfo(
    val chapterNumber: Int?,
    val currentPage: Int,
    val totalPages: Int,
    val finished: Boolean,
)

/** 行内阅读按钮的语义：没有进度 / 续读 / 已读完重读（含页数未知只能从头读）。 */
enum class HistoryReadingAction {
    NONE,
    RESUME,
    REREAD,
}

enum class HistoryEmptyState {
    ALL_EMPTY,
    SOURCE_EMPTY,
    SEARCH_EMPTY,
}

data class HistoryClearSummary(
    val singleSource: Boolean,
    val sourceCount: Int,
    val totalCount: Int,
    val canClearAll: Boolean,
)

private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault())
private val YEAR_DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())

/**
 * 以本地时区 00:00 为界把一次阅读时间归到四个组之一：
 * 今天 / 昨天 / 最近七天（7 天前 00:00–昨日 00:00）/ 更早。
 */
fun historyTimeGroup(
    epochMillis: Long,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): HistoryTimeGroup {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val yesterdayStart = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val recentStart = today.minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
    return when {
        epochMillis >= todayStart -> HistoryTimeGroup.TODAY
        epochMillis >= yesterdayStart -> HistoryTimeGroup.YESTERDAY
        epochMillis >= recentStart -> HistoryTimeGroup.RECENT_SEVEN_DAYS
        else -> HistoryTimeGroup.EARLIER
    }
}

/**
 * 行内时间：今天 `HH:mm`；昨天 `昨天 HH:mm`；更早 `MM-dd HH:mm`，跨年用 `yyyy-MM-dd HH:mm`。
 */
fun historyTimeText(
    epochMillis: Long,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    yesterdayLabel: String = "昨天",
): String {
    if (epochMillis <= 0) return ""
    val time = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val nowYear = Instant.ofEpochMilli(nowMillis).atZone(zone).year
    return when (historyTimeGroup(epochMillis, nowMillis, zone)) {
        HistoryTimeGroup.TODAY -> time.format(TIME_FORMATTER)
        HistoryTimeGroup.YESTERDAY -> "$yesterdayLabel ${time.format(TIME_FORMATTER)}"
        HistoryTimeGroup.RECENT_SEVEN_DAYS, HistoryTimeGroup.EARLIER -> {
            if (time.year == nowYear) {
                time.format(DATE_TIME_FORMATTER)
            } else {
                time.format(YEAR_DATE_TIME_FORMATTER)
            }
        }
    }
}

/** 按时间分组，组按 今天→昨天→最近七天→更早 排列；组内保持最近阅读时间倒序。 */
fun groupHistoryEntries(
    entries: List<UnifiedHistoryEntry>,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<HistoryGroupSection> {
    val sorted = entries.sortedByDescending { it.updatedAt }
    return HistoryTimeGroup.entries.mapNotNull { group ->
        val list = sorted.filter { historyTimeGroup(it.updatedAt, nowMillis, zone) == group }
        if (list.isEmpty()) null else HistoryGroupSection(group, list)
    }
}

/** 有阅读进度且总页数已知时，行内显示「续读 x/y」或「第 n 话 · x/y」。 */
fun historyProgressInfo(entry: UnifiedHistoryEntry): HistoryProgressInfo? {
    if (!entry.hasProgress || entry.total <= 0) return null
    val total = entry.total
    return HistoryProgressInfo(
        chapterNumber = entry.chapterNumber?.takeIf { it > 0 },
        currentPage = (entry.page + 1).coerceIn(1, total),
        totalPages = total,
        finished = entry.page + 1 >= total,
    )
}

/**
 * 与 [readerEntryPage] 同一套判据：已读完（含页数未知）时按钮是「重读」。
 * 页数未知时 [historyProgressInfo] 不返回进度，避免出现「续读 x/0」的半截文案。
 */
fun historyReadingAction(entry: UnifiedHistoryEntry): HistoryReadingAction {
    if (!entry.hasProgress) return HistoryReadingAction.NONE
    return if (entry.total <= 0 || entry.page < 0 || entry.page + 1 >= entry.total) {
        HistoryReadingAction.REREAD
    } else {
        HistoryReadingAction.RESUME
    }
}

/** 空态判定：搜索无结果 > 单源筛选空 > 全部空。 */
fun historyEmptyState(
    entryCount: Int,
    keyword: String,
    selectedSource: Int?,
    totalCount: Int,
): HistoryEmptyState? {
    if (entryCount > 0) return null
    if (keyword.isNotBlank()) return HistoryEmptyState.SEARCH_EMPTY
    if (selectedSource != null && totalCount > 0) return HistoryEmptyState.SOURCE_EMPTY
    return HistoryEmptyState.ALL_EMPTY
}

/** 清空弹窗的范围：单选来源时可只清当前源；全库只剩这个源时「清空全部来源」禁用。 */
fun historyClearSummary(
    selectedSource: Int?,
    totalCount: Int,
    sourceCount: Int,
): HistoryClearSummary {
    val total = totalCount.coerceAtLeast(0)
    val source = sourceCount.coerceAtLeast(0)
    return if (selectedSource == null) {
        HistoryClearSummary(
            singleSource = false,
            sourceCount = total,
            totalCount = total,
            canClearAll = true,
        )
    } else {
        HistoryClearSummary(
            singleSource = true,
            sourceCount = source,
            totalCount = total,
            canClearAll = total > source,
        )
    }
}
