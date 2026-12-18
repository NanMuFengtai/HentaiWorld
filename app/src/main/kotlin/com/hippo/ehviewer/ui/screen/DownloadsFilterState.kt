package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.util.containsIgnoreCase
import com.hippo.ehviewer.download.DownloadsFilterMode
import kotlinx.serialization.Serializable

@Serializable
data class DownloadsFilterState(
    val mode: DownloadsFilterMode,
    val label: String?,
    val state: Int = -1,
    val keyword: String = "",
)

fun DownloadsFilterState.take(info: DownloadInfo) = mode.take(info, label) &&
    (state == -1 || info.state == state) &&
    with(info) {
        title.containsIgnoreCase(keyword) ||
            titleJpn.containsIgnoreCase(keyword) ||
            simpleTags?.any { it.containsIgnoreCase(keyword) } == true
    }

/** 下载页空态的原因：区分「库里本来就没有」和「搜索/筛选把结果筛没了」。 */
enum class DownloadsEmptyKind {
    None,
    NoDownloads,
    SearchMiss,
    FilterMiss,
}

fun DownloadsFilterState.emptyKind(totalCount: Int, visibleCount: Int): DownloadsEmptyKind = when {
    visibleCount > 0 -> DownloadsEmptyKind.None
    totalCount <= 0 -> DownloadsEmptyKind.NoDownloads
    keyword.isNotBlank() -> DownloadsEmptyKind.SearchMiss
    else -> DownloadsEmptyKind.FilterMiss
}

val DownloadsFilterState.hasActiveFilter: Boolean
    get() = label != "" || state != -1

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
