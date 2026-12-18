package com.hippo.ehviewer.progress

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.picacg.PicacgId
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.jm.JmHistory
import com.hippo.ehviewer.nhentai.NhentaiHistory
import com.hippo.ehviewer.picacg.PicacgHistory

/** 一条下载记录对应的「统一进度键」：site + Room 用的 gid + ProgressStore 用的字符串 id。 */
data class ReadingProgressTarget(val site: String, val gid: Long, val id: String)

internal fun readingProgressTargetOf(site: String, gid: Long, gidText: String?): ReadingProgressTarget {
    val id = if (site == SiteKey.PICACG) {
        gidText?.takeIf { it.isNotBlank() } ?: PicacgId.prefixOf(gid)
    } else {
        gid.toString()
    }
    return ReadingProgressTarget(site, gid, id)
}

internal fun readingProgressTargetOf(info: DownloadInfo): ReadingProgressTarget = readingProgressTargetOf(info.site, info.gid, info.gidText)

/**
 * 重置「所有已下载画廊」的阅读进度（12-18 清单 ①）。
 *
 * - 只处理下载列表里的条目，不能清到未下载的 E 站浏览进度；
 * - Room `PROGRESS`、统一 `ProgressStore`（progress.json）、nhentai/哔咔/禁漫 history JSON 四处一起清，
 *   否则详情页按 ProgressStore 优先读，仍会显示旧进度（或旧 JSON 兜底复活）。
 * - 历史条目本身保留（清的是进度，不是浏览记录）。
 */
internal suspend fun resetReadingProgress(targets: Collection<ReadingProgressTarget>) {
    for (target in targets.distinctBy { it.site to it.gid }) {
        EhDB.clearReadProgress(target.site, target.gid)
        ProgressStore.remove(target.site, target.id)
        when (target.site) {
            SiteKey.NHENTAI -> NhentaiHistory.clearProgress(target.gid)
            SiteKey.JM -> JmHistory.clearProgress(target.gid)
            SiteKey.PICACG -> PicacgHistory.clearProgress(target.id)
        }
    }
    ProgressStore.flush()
}
