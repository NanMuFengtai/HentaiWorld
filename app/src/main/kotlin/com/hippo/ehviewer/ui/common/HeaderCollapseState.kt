package com.hippo.ehviewer.ui.common

enum class HeaderCollapseStage {
    Expanded,
    SearchCollapsed,
    AllCollapsed,
}

/**
 * 顶栏两级收放的纯状态机（单位与阈值由调用方用 px 或 dp 统一传入）。
 *
 * - 向下滚（[onScroll] 参数为正）累计达到第一阈值：只收搜索条；
 * - 继续向下累计达到第二阈值：再收源标签 + 二级栏目；
 * - 反向（向上滚，参数为负）累计达到回显阈值：两级一起回来；
 * - 中途反向会清掉另一方向的累计，不会把反向前的位移接着算。
 */
class HeaderCollapseState(
    private val firstCollapseThreshold: Float,
    private val secondCollapseThreshold: Float,
    private val revealThreshold: Float,
) {
    init {
        require(firstCollapseThreshold > 0f && secondCollapseThreshold > 0f && revealThreshold > 0f)
    }

    var stage: HeaderCollapseStage = HeaderCollapseStage.Expanded
        private set

    private var downAccum = 0f
    private var upAccum = 0f

    fun onScroll(delta: Float): HeaderCollapseStage {
        if (delta == 0f) return stage
        if (delta > 0f) {
            upAccum = 0f
            if (stage == HeaderCollapseStage.AllCollapsed) {
                downAccum = 0f
                return stage
            }
            downAccum += delta
            val threshold = if (stage == HeaderCollapseStage.Expanded) {
                firstCollapseThreshold
            } else {
                secondCollapseThreshold
            }
            if (downAccum >= threshold) {
                stage = if (stage == HeaderCollapseStage.Expanded) {
                    HeaderCollapseStage.SearchCollapsed
                } else {
                    HeaderCollapseStage.AllCollapsed
                }
                downAccum = 0f
            }
        } else {
            downAccum = 0f
            if (stage == HeaderCollapseStage.Expanded) {
                upAccum = 0f
                return stage
            }
            upAccum += -delta
            if (upAccum >= revealThreshold) {
                stage = HeaderCollapseStage.Expanded
                upAccum = 0f
            }
        }
        return stage
    }

    fun reset() {
        stage = HeaderCollapseStage.Expanded
        downAccum = 0f
        upAccum = 0f
    }
}
