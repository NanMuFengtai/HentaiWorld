package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.model.DownloadInfo
import com.hippo.ehviewer.download.downloadDir
import com.hippo.ehviewer.download.tempDownloadDir
import java.io.File

/** 下载卡片「更多」菜单里的可用动作；按实际能力与状态增删，不留灰项。 */
enum class DownloadItemAction {
    ViewDetail,
    ContinueReading,
    Chapters,
    Redownload,
    ExportCbz,
    MoveLabel,
    Delete,
}

fun canContinueReading(info: DownloadInfo): Boolean = info.state == DownloadInfo.STATE_FINISH

/** 重新下载会清掉已下载页面重新拉取：下载中/等待中不做，避免打断正在跑的任务。 */
fun canRedownload(info: DownloadInfo): Boolean = when (info.state) {
    DownloadInfo.STATE_FINISH, DownloadInfo.STATE_NONE, DownloadInfo.STATE_FAILED -> true
    else -> false
}

fun canExportDownload(info: DownloadInfo): Boolean = info.state == DownloadInfo.STATE_FINISH

fun downloadItemActions(info: DownloadInfo, hasChapters: Boolean): List<DownloadItemAction> = buildList {
    add(DownloadItemAction.ViewDetail)
    if (canContinueReading(info)) add(DownloadItemAction.ContinueReading)
    if (hasChapters) add(DownloadItemAction.Chapters)
    if (canRedownload(info)) add(DownloadItemAction.Redownload)
    if (canExportDownload(info)) add(DownloadItemAction.ExportCbz)
    add(DownloadItemAction.MoveLabel)
    add(DownloadItemAction.Delete)
}

/** 多选「开始」只作用于未开始/暂停（STATE_NONE）与失败项，不重下已完成的本。 */
fun startableDownloads(infos: List<DownloadInfo>): List<DownloadInfo> = infos.filter {
    it.state == DownloadInfo.STATE_NONE || it.state == DownloadInfo.STATE_FAILED
}

/** 多选「暂停」只作用于正在下载（含归档中）与排队中的项。 */
fun pausableDownloads(infos: List<DownloadInfo>): List<DownloadInfo> = infos.filter {
    it.state == DownloadInfo.STATE_DOWNLOAD || it.state == DownloadInfo.STATE_WAIT
}

fun hasActiveDownloads(infos: List<DownloadInfo>): Boolean = infos.any {
    it.state == DownloadInfo.STATE_DOWNLOAD || it.state == DownloadInfo.STATE_WAIT
}

/** 全选/取消全选的口径：当前筛选可见列表非空且每一项都已选中。 */
fun allVisibleSelected(visibleKeys: Collection<String>, selection: DownloadSelectionState): Boolean = visibleKeys.isNotEmpty() && visibleKeys.all { selection.contains(it) }

/** 搜索框收起时的口径：输入框里是什么词就按什么词生效（空白 → 清空搜索）。 */
fun normalizeSearchKeyword(input: String): String = input.trim().replace(Regex("\\s+"), " ")

/** 单个目录（含子目录）的字节数；目录不存在/不可读时按 0（调用方据此隐藏大小行）。 */
fun directoryBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    return runCatching {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)
}

/**
 * 删除/重新下载弹窗的「预计释放」口径：选中条目下载目录 + 临时目录里的实际文件大小之和，
 * 读不到（目录不存在/没有文件）就返回 null，界面隐藏整行，不拿页数瞎猜。
 */
fun estimateReleaseBytes(infos: List<DownloadInfo>): Long? {
    val total = infos.sumOf { info ->
        directoryBytes(info.downloadDir?.let { File(it.toString()) }) +
            directoryBytes(info.tempDownloadDir?.let { File(it.toString()) })
    }
    return total.takeIf { it > 0L }
}

/** 弹窗里的「预计释放」仅在勾选删除本地文件且确实读到大于 0 的占用时显示。 */
fun showReleaseEstimate(deleteFiles: Boolean, releaseBytes: Long?): Boolean = deleteFiles && (releaseBytes ?: 0L) > 0L
