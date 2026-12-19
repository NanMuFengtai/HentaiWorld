package com.hippo.ehviewer.download

/**
 * 暂停收尾时的已下页数：取内存记录与当前执行体观察值的较大者。
 * 回调会经命令队列派发；暂停恰好插在回调之前时，旧值不能把真实进度覆盖回 0。
 */
fun pausedFinishedPages(current: Int, observed: Int): Int = maxOf(current, observed)

/**
 * 暂停收尾时的整本页数：沿用 finishCurrent 的口径，用源给出的整本页数与记录页数取大。
 * 哔咔多话本下载中途暂停时，记录里可能还是单话页数，不能拿它当分母。
 */
fun pausedPageTotal(currentPages: Int, bookTotal: Int): Int = maxOf(currentPages, bookTotal)
