package com.hippo.ehviewer.ui.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.progress.ProgressStore

/**
 * 详情页读统一进度表（[ProgressStore]）。
 *
 * 为什么不直接用 Flow：统一表是同步内存表 + 异步落盘，给不了 Room 那种 Flow；
 * 所以它是「版本号 + 重读」：每次 [ProgressStore.set] 版本 +1，这里跟着重组。
 *
 * 读不到的源/旧数据一律返回 null，调用方自己退回原来的机制（EhDB / 各源 history），
 * 不许把老用户已有的进度弄丢。
 */
@Composable
fun rememberProgressEntry(site: String, id: String?): ProgressStore.Entry? {
    val version by ProgressStore.version.collectAsState()
    return remember(version, site, id) {
        id?.takeIf { it.isNotBlank() }?.let { ProgressStore.entryOf(site, it) }
    }
}

/**
 * 六源统一的续读文案（用户 12-13 定的口径）：
 * - 有进度且没读完：`续读 x/y`
 * - 有进度且已到最后一页：`重读`
 * - 没有进度：`开始阅读`
 *
 * [total] 是这本的总页数；<=0（还没拿到详情）时按「没有进度」处理，别显示半截文案。
 */
@Composable
fun resumeLabel(page: Int?, total: Int): String {
    if (page == null || page < 0 || total <= 0) return stringResource(R.string.progress_start)
    return if (page + 1 >= total) {
        stringResource(R.string.progress_reread)
    } else {
        stringResource(R.string.progress_resume, page + 1, total)
    }
}

/**
 * 主按钮点击后进入的起始页（0 基），和 [resumeLabel] 同一套判据：
 * - 没读过 / 页数未知：第一页；
 * - 读到一半（文案是「续读 x/y」）：上次那一页；
 * - 已读到最后（文案是「重读」）：回到第一页，不能把末页再传下去。
 */
fun readerEntryPage(resumePage: Int?, total: Int): Int {
    if (resumePage == null || resumePage < 0 || total <= 0) return 0
    if (resumePage + 1 >= total) return 0
    return resumePage.coerceIn(0, total - 1)
}
