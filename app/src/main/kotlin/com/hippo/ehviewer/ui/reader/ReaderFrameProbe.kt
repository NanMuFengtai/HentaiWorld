package com.hippo.ehviewer.ui.reader

import android.os.SystemClock
import com.hippo.ehviewer.util.AppLog

/**
 * 翻页首帧埋点：手势/按键触发翻页 → 新页第一帧真正画出来，差多少毫秒。
 *
 * 为什么要在 App 里埋：`adb screencap` 一次 1.8–2.4s，按帧取样根本量不到 100ms；
 * logcat 的页面状态迁移只能给到百毫秒级。这里用 `withFrameNanos` 卡在真实绘制帧上，
 * 打一行 `READER-FIRST-FRAME` 日志，质检 grep 这一行就能拿到每页耗时。
 *
 * 判定口径：
 * - `mark()` 在翻页入口（点按区域 / 音量键）调用，记下"从哪一页出发"；
 * - `onFrame(pageIndex)` 在新页第一帧后调用；
 * - 只认"目标屏里的页"（[isTarget] 由阅读器按当前 pager 状态给出），
 *   预取/相邻页提前组合不会误算。
 */
object ReaderFrameProbe {

    @Volatile
    private var startAt = 0L

    @Volatile
    private var fromPage = -1

    /** 日志里的来源标识，形如 `nhentai/某标题`。 */
    @Volatile
    var tag: String = "-"

    /** 这次翻页是向前还是向后。 */
    @Volatile
    private var forward = true

    /** 翻页入口调用：[from] 出发页（0 基），[forward] 方向。 */
    fun mark(from: Int, forward: Boolean) {
        startAt = SystemClock.uptimeMillis()
        fromPage = from
        this.forward = forward
    }

    /** 新页第一帧画完后调用。 */
    fun onFrame(pageIndex: Int) {
        val start = startAt
        if (start == 0L) return
        // 方向对不上的是预取/相邻页提前组合，不算这一次翻页
        if (if (forward) pageIndex <= fromPage else pageIndex >= fromPage) return
        startAt = 0L
        val cost = SystemClock.uptimeMillis() - start
        AppLog.i(
            "READER-FIRST-FRAME",
            "src=$tag from=${fromPage + 1} to=${pageIndex + 1} ms=$cost",
        )
        fromPage = pageIndex
    }
}
