package com.hippo.ehviewer.block

/**
 * 自动屏蔽把连续页滤空时，单次加载（Paging load / 搜索结果一批）最多读取的页数（含触发页）。
 * 到上限仍无可见项就进入待继续状态，必须由用户显式继续，避免无上限自动追页。
 */
internal const val AUTO_BLOCK_MAX_PAGES_PER_LOAD = 4

/**
 * Paging 续取到上限、仍有下一页时用来暂停自动 append 的轻量异常。
 * 不是网络/限流错误：UI 只显示「更多/继续加载」入口，不写错误日志。
 */
class AutoBlockContinuationPendingException : Exception() {
    override fun fillInStackTrace(): Throwable = this
}
