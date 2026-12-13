package com.hippo.ehviewer.ui.reader

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.ehviewer.core.reader.TwoPagePager
import com.hippo.ehviewer.gallery.PageLoader
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull

/**
 * 滑块 / 页码 / pager 三者同步。
 *
 * 单页模式下 pager 的单位就是逻辑页；双页模式下 pager 的单位是「屏」，
 * 所以通过 [TwoPagePager] 把屏号换算成逻辑页（反之亦然），
 * 对外仍然只暴露逻辑页（[sliderValue]、[PageLoader.startPage]），进度存储不用改。
 *
 * 两个方向都常驻：翻屏/滚动 → 滑块；拖动滑块 → 跳 pager。
 * 用 [dragging] 而不是「组合时判断一次」来避免两个方向互相打架
 * （拖动期间忽略 pager 回推，松手后恢复跟随）。
 */
@Stable
class SliderPagerDoubleSync(
    private val lazyListState: LazyListState,
    private val pagerState: PagerState,
    private val pageLoader: PageLoader,
) {
    /** 用户正在拖滑块：这段时间 pager 的变化不回推滑块，避免和拖动打架。 */
    private var dragging by mutableStateOf(false)

    var sliderValue by mutableIntStateOf(pageLoader.startPage + 1)
        private set

    fun sliderScrollTo(index: Int) {
        dragging = true
        sliderValue = index.coerceIn(1, pageLoader.size)
    }

    fun reset() {
        dragging = false
    }

    @Composable
    fun Sync(webtoon: Boolean, twoPage: TwoPagePager?, onPageSelected: () -> Unit) {
        // 屏号 ↔ 页号只有这一条换算（progressPageOf / displayIndexOf），别再各写一份
        val pageOf = remember(twoPage) { { screen: Int -> progressPageOf(screen, twoPage) } }
        val screenOf = remember(twoPage) { { page: Int -> displayIndexOf(page, twoPage) } }
        val currentOnPageSelected by rememberUpdatedState(onPageSelected)

        // pager / 列表 → 滑块
        val followFlow = remember(webtoon, pageOf) {
            if (webtoon) {
                snapshotFlow {
                    with(lazyListState.layoutInfo) {
                        // 「屏幕中心落在哪一项」就是当前页。
                        // 原条件要求整张图都塞进视口（offset <= 视口底 - 图高），
                        // 条漫单张图常常比屏幕还高，条件永远不成立 → startPage 一直是 0，
                        // 进度写进去永远是第 1 页（禁漫 12-13 实测：翻到第 3 屏，progress.json 里还是 page=0）。
                        val center = viewportStartOffset + (viewportEndOffset - viewportStartOffset) / 2
                        visibleItemsInfo.lastOrNull { it.offset <= center }?.index
                            ?: visibleItemsInfo.firstOrNull()?.index
                    }
                }.filterNotNull()
            } else {
                snapshotFlow { pageOf(pagerState.currentPage) }
            }
        }
        LaunchedEffect(followFlow) {
            followFlow.collect { page ->
                AppLog.i("ReaderSync", "follow page=$page dragging=$dragging startPage=${pageLoader.startPage} auto=${pageLoader.autoSaveProgress}")
                if (dragging) return@collect
                if (sliderValue != page + 1) sliderValue = page + 1
                pageLoader.startPage = page
                // 条漫滚动是即时的，进度到这儿就能落；左右翻页还要等 settle，走下面那条 targetPage
                if (webtoon) pageLoader.markVisited(page)
                currentOnPageSelected()
            }
        }

        // 左右翻页的进度提前落盘。
        //
        // pager 的 targetPage 在动画一开始就是目标页，而 currentPage 要滑过中点才变、startPage 要 settle 完才写，
        // 实测「翻页 → 磁盘变成新页」要 271~796ms（质检 12-13），这段时间被杀就丢那一页。
        // 用 targetPage 记进度，窗口缩到一次写盘。
        LaunchedEffect(pagerState, webtoon, pageOf) {
            if (webtoon) return@LaunchedEffect
            snapshotFlow { pageOf(pagerState.targetPage) }.collect { page ->
                pageLoader.markVisited(page)
            }
        }

        // 滑块 → pager / 列表（只在拖动期间生效）
        LaunchedEffect(webtoon, screenOf, dragging) {
            if (!dragging) return@LaunchedEffect
            snapshotFlow { sliderValue - 1 }.collectLatest { page ->
                if (webtoon) {
                    lazyListState.scrollToItem(page)
                } else {
                    pagerState.animateScrollToPage(screenOf(page))
                }
                pageLoader.startPage = page
            }
        }
    }
}

@Stable
@Composable
fun rememberSliderPagerDoubleSyncState(
    lazyListState: LazyListState,
    pagerState: PagerState,
    pageLoader: PageLoader,
): SliderPagerDoubleSync = remember {
    SliderPagerDoubleSync(lazyListState, pagerState, pageLoader)
}
