package com.hippo.ehviewer.ui.common

/**
 * 列表请求代次门：reload/切换条件后旧请求即使晚到也不能改列表或清掉新请求的 loading。
 * [begin] 开新代次并接管 loading；旧代次的 [finish] 返回 false，只有最新代次能收尾。
 */
internal class ListRequestGate {
    private var generation = 0L
    private var loadingGeneration = 0L

    val isLoading: Boolean
        get() = loadingGeneration != 0L && loadingGeneration == generation

    fun begin(): Long {
        generation += 1
        loadingGeneration = generation
        return generation
    }

    fun isCurrent(token: Long): Boolean = token == generation

    /** 返回 true 表示这次完成属于最新请求，调用方应把 loading 置回 false。 */
    fun finish(token: Long): Boolean {
        if (token != generation || loadingGeneration != token) return false
        loadingGeneration = 0L
        return true
    }
}
