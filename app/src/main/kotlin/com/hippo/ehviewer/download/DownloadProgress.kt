package com.hippo.ehviewer.download

/**
 * 暂停收尾时的已下页数：取内存记录与当前执行体观察值的较大者。
 * 回调会经命令队列派发；暂停恰好插在回调之前时，旧值不能把真实进度覆盖回 0。
 */
fun pausedFinishedPages(current: Int, observed: Int): Int = maxOf(current, observed)
