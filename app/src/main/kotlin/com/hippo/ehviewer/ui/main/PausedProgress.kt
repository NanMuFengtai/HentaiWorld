package com.hippo.ehviewer.ui.main

import com.ehviewer.core.database.model.DownloadInfo

/** 停下来之后还剩几页没下（用于「已暂停 · 18/24」）。 */
data class PausedProgress(val finished: Int, val pages: Int)

/**
 * 卡片上 `STATE_NONE` 的文案判据（纯函数，单测锁住）。
 *
 * `STATE_NONE` 有两个意思：真的没开始过，和「下到一半停了」（抽空/杀进程/手动暂停）。
 * 后者必须显示成「已暂停 · 18/24」——盘上明明有 18 页，只写「未启动」会让用户以为
 * 这本书从来没下过，然后去点「下载」重下一遍。
 *
 * @return null = 未启动；非 null = 已暂停，带进度
 */
fun downloadPausedProgress(state: Int, finished: Int, pages: Int): PausedProgress? = when {
    state != DownloadInfo.STATE_NONE -> null
    pages <= 0 -> null
    // 已经知道这本有多少页（>0）时，0 页完成也可能是「断网重试循环中暂停」：
    // 筛选计数本来就把 STATE_NONE 算作已暂停，卡片也显示「已暂停 · 0/y」才不会自相矛盾。
    // 满页但还没结算（杀在最后一页之后）：照样是「停了下来」，显示 24/24 比「未启动」诚实。
    else -> PausedProgress(finished = finished.coerceAtLeast(0), pages = pages)
}
