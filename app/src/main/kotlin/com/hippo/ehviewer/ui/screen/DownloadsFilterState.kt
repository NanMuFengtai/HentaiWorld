package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.util.containsIgnoreCase
import com.hippo.ehviewer.download.DownloadsFilterMode
import kotlinx.serialization.Serializable

@Serializable
data class DownloadsFilterState(
    val mode: DownloadsFilterMode,
    val label: String?,
    val status: DownloadStatusFilter = DownloadStatusFilter.ALL,
    val keyword: String = "",
)

/** 下载页状态筛选条：顺序即界面顺序，全部 / 下载中 / 等待中 / 已暂停 / 失败 / 已完成。 */
enum class DownloadStatusFilter {
    ALL,
    DOWNLOADING,
    WAITING,
    PAUSED,
    FAILED,
    FINISHED,
    ;

    fun matches(info: DownloadInfo): Boolean = when (this) {
        ALL -> true
        // 「下载中（含归档中）」：归档中的条目仍是 STATE_DOWNLOAD 且 archiving=true。
        DOWNLOADING -> info.state == DownloadInfo.STATE_DOWNLOAD
        WAITING -> info.state == DownloadInfo.STATE_WAIT
        // 未启动/暂停都是 STATE_NONE。
        PAUSED -> info.state == DownloadInfo.STATE_NONE
        FAILED -> info.state == DownloadInfo.STATE_FAILED
        FINISHED -> info.state == DownloadInfo.STATE_FINISH
    }
}

/** 状态筛选条上的计数：基于「搜索词 + 标签/作者/自定义筛选」之后、状态筛选之前的列表。 */
data class DownloadStatusCounts(
    val all: Int,
    val downloading: Int,
    val waiting: Int,
    val paused: Int,
    val failed: Int,
    val finished: Int,
) {
    fun count(status: DownloadStatusFilter): Int = when (status) {
        DownloadStatusFilter.ALL -> all
        DownloadStatusFilter.DOWNLOADING -> downloading
        DownloadStatusFilter.WAITING -> waiting
        DownloadStatusFilter.PAUSED -> paused
        DownloadStatusFilter.FAILED -> failed
        DownloadStatusFilter.FINISHED -> finished
    }
}

fun downloadStatusCounts(infos: List<DownloadInfo>): DownloadStatusCounts {
    var downloading = 0
    var waiting = 0
    var paused = 0
    var failed = 0
    var finished = 0
    infos.forEach { info ->
        when (info.state) {
            DownloadInfo.STATE_DOWNLOAD -> downloading++
            DownloadInfo.STATE_WAIT -> waiting++
            DownloadInfo.STATE_NONE -> paused++
            DownloadInfo.STATE_FAILED -> failed++
            DownloadInfo.STATE_FINISH -> finished++
        }
    }
    return DownloadStatusCounts(
        all = infos.size,
        downloading = downloading,
        waiting = waiting,
        paused = paused,
        failed = failed,
        finished = finished,
    )
}

fun DownloadsFilterState.matchesKeyword(info: DownloadInfo): Boolean = with(info) {
    title.containsIgnoreCase(keyword) ||
        titleJpn.containsIgnoreCase(keyword) ||
        simpleTags?.any { it.containsIgnoreCase(keyword) } == true
}

/** 搜索词 + 标签/作者筛选（不含状态）。状态计数与空态判定都以它为准。 */
fun DownloadsFilterState.matchesBase(info: DownloadInfo): Boolean = mode.take(info, label) && matchesKeyword(info)

fun DownloadsFilterState.take(info: DownloadInfo): Boolean = matchesBase(info) && status.matches(info)

/** 下载页空态的原因：区分「库里本来就没有」和「搜索/筛选把结果筛没了」。 */
enum class DownloadsEmptyKind {
    None,
    NoDownloads,
    SearchMiss,
    FilterMiss,
}

/**
 * 空态优先级：
 * 1. 库本身为空 → 还没有下载；
 * 2. 有关键词且忽略状态/标签后在库中无匹配 → 没有找到相关下载；
 * 3. 有关键词有匹配但叠加标签/状态后为空，或无词仅筛选为空 → 当前条件下没有下载。
 */
fun DownloadsFilterState.emptyKind(libraryTotal: Int, keywordMatchCount: Int, visibleCount: Int): DownloadsEmptyKind = when {
    visibleCount > 0 -> DownloadsEmptyKind.None
    libraryTotal <= 0 -> DownloadsEmptyKind.NoDownloads
    keyword.isNotBlank() && keywordMatchCount <= 0 -> DownloadsEmptyKind.SearchMiss
    else -> DownloadsEmptyKind.FilterMiss
}

val DownloadsFilterState.hasActiveFilter: Boolean
    get() = label != "" || status != DownloadStatusFilter.ALL

/**
 * 下载列表用来判断「列表成员、标签或状态真的变了」的签名。
 *
 * `DownloadManager.downloadInfoList` 是普通 MutableList；后台删下载（单删、导出后删除）或改状态时
 * 页面未必重组合。监听 `DownloadManager.notifyFlow` 后比对签名，只有真的变了才刷新列表与计数，
 * 避免把每次进度通知都当成结构变化。
 */
data class DownloadSignatureEntry(
    val key: String,
    val label: String?,
    val state: Int,
)

fun downloadSignatureOf(infos: List<DownloadInfo>): Set<DownloadSignatureEntry> = infos.mapTo(LinkedHashSet()) { DownloadSignatureEntry(it.selectionKey, it.label, it.state) }
