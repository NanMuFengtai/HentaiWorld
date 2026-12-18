package com.hippo.ehviewer.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.nhentai.NhentaiApi
import com.hippo.ehviewer.picacg.PicacgRepository
import com.hippo.ehviewer.ui.LocalNavDrawerState
import com.hippo.ehviewer.ui.destinations.CategoryPageScreenDestination
import com.hippo.ehviewer.ui.destinations.DownloadsScreenDestination
import com.hippo.ehviewer.ui.destinations.SearchPageScreenDestination
import com.hippo.ehviewer.ui.destinations.SettingsScreenDestination
import com.hippo.ehviewer.ui.destinations.UnifiedFavoritesScreenDestination
import com.hippo.ehviewer.ui.destinations.UnifiedHistoryScreenDestination
import com.hippo.ehviewer.ui.screen.FavouritesScreen
import com.hippo.ehviewer.ui.screen.HomePageScreen
import com.hippo.ehviewer.ui.screen.SubscriptionScreen
import com.hippo.ehviewer.ui.screen.ToplistScreen
import com.hippo.ehviewer.ui.screen.WhatshotScreen
import com.hippo.ehviewer.ui.screen.hitomi.HITOMI_MODE_LATEST
import com.hippo.ehviewer.ui.screen.hitomi.HITOMI_MODE_POPULAR
import com.hippo.ehviewer.ui.screen.hitomi.HitomiListArgs
import com.hippo.ehviewer.ui.screen.hitomi.HitomiListScreen
import com.hippo.ehviewer.ui.screen.htmanga.HtmangaListArgs
import com.hippo.ehviewer.ui.screen.htmanga.HtmangaListScreen
import com.hippo.ehviewer.ui.screen.jm.JmFavoriteScreen
import com.hippo.ehviewer.ui.screen.jm.JmListScreen
import com.hippo.ehviewer.ui.screen.nhentai.NhentaiListArgs
import com.hippo.ehviewer.ui.screen.nhentai.NhentaiListScreen
import com.hippo.ehviewer.ui.screen.nhentai.NhentaiTagsScreen
import com.hippo.ehviewer.ui.screen.picacg.PICACG_MODE_CATEGORY
import com.hippo.ehviewer.ui.screen.picacg.PICACG_MODE_FAVORITES
import com.hippo.ehviewer.ui.screen.picacg.PICACG_MODE_POPULAR
import com.hippo.ehviewer.ui.screen.picacg.PicacgListArgs
import com.hippo.ehviewer.ui.screen.picacg.PicacgListScreen
import com.hippo.ehviewer.ui.screen.research.openUnifiedSearch
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 标签条上六个源的顺序（也是 pager 的页序）：E → N → hitomi → 绅士 → 哔咔 → 禁漫。 */
internal val SOURCE_PAGER_ORDER = intArrayOf(
    Sites.EH,
    Sites.NHENTAI,
    Sites.HITOMI,
    Sites.HTMANGA,
    Sites.PICACG,
    Sites.JM,
)

/**
 * 连页切源的把柄：内容页里的源标签条只认这个，不再直接写 `Settings.contentSource`。
 */
interface SourcePagerHandle {
    val currentSite: Int
    fun switchTo(site: Int)
}

/** pager 不在时是 null，标签条退回「直接写设置」的老行为（非连页的页面用）。 */
val LocalSourcePager = compositionLocalOf<SourcePagerHandle?> { null }

/**
 * 宿主模式标记：非 null 时，各站列表页里的 `SearchBarScreen` 只交出内容、不再自己画顶栏。
 *
 * 顶栏（搜索条 + 源标签条）由连页宿主统一画一份并固定住，左右滑切只动内容
 * （用户 12-12 下午：搜索栏不能跟着整页滑走）。
 */
val LocalSourcePagerHostPadding = compositionLocalOf<PaddingValues?> { null }

/** 页面把「顶栏该不该收起」报给宿主；只有当前页会被组合，所以收到的一定是当前页。 */
internal val LocalSectionKey = compositionLocalOf<String?> { null }

/** 当前列表页注册到右下菜单「本页」组的操作；宿主读它，而不是自己猜。 */
val LocalQuickPageActions = compositionLocalOf<MutableState<List<QuickMenuItem>>> { mutableStateOf(emptyList()) }

/**
 * 六个内容源连成一页：顶栏固定，只有下面的内容左右滑。
 *
 * 与旧版的区别：旧版把每个站的整页（含自己的搜索条）塞进 pager，滑的时候连搜索条一起滑走。
 */
@Composable
context(_: com.hippo.ehviewer.ui.tools.DialogState, _: DestinationsNavigator)
fun SourcePager(
    navigator: DestinationsNavigator,
    modifier: Modifier = Modifier,
) {
    val order = SOURCE_PAGER_ORDER
    val initialPage = order.indexOf(Settings.contentSource.value).coerceIn(0, order.lastIndex)
    val pagerState = rememberPagerState(initialPage = initialPage) { order.size }
    val scope = rememberCoroutineScope()
    var headerResetToken by remember { mutableIntStateOf(0) }
    val pagerScrollToTop = remember {
        SourcePagerScrollToTopState(onRequest = { headerResetToken++ })
    }

    val holder = rememberSaveableStateHolder()
    val signedIn = PicacgRepository.signedIn()
    val tabs = remember(signedIn) { order.map { sourceTabs(it, signedIn) } }
    val selections = tabs.map { choices ->
        rememberSaveable(choices.size) { mutableStateOf(choices.first().key) }
    }
    val current = pagerState.currentPage
    // 栏目算一层「软层级」：在非主页栏目按返回，先回主页栏目，而不是直接退出应用。
    // 它不压导航栈（栏目切换本身不发 navigate），只在返回时兜一次；主页栏目按返回照旧退出。
    val homeKeyOfCurrent = tabs[current].firstOrNull()?.key
    val selectedKeyOfCurrent = selections[current].value
    BackHandler(enabled = homeKeyOfCurrent != null && selectedKeyOfCurrent != homeKeyOfCurrent) {
        homeKeyOfCurrent?.let {
            selections[current].value = it
            headerResetToken++
        }
    }
    // 本页操作（随机/刷新/跳页/末页）由当前列表页注册，供右下菜单的「本页」组用。
    val pageActions = remember { mutableStateOf<List<QuickMenuItem>>(emptyList()) }
    val handle = remember(pagerState, scope) {
        object : SourcePagerHandle {
            override val currentSite: Int
                get() = order[pagerState.currentPage.coerceIn(0, order.lastIndex)]
            override fun switchTo(site: Int) {
                val index = order.indexOf(site)
                if (index >= 0 && index != pagerState.currentPage) {
                    scope.launch { pagerState.animateScrollToPage(index) }
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        val site = order[pagerState.currentPage]
        if (Settings.contentSource.value != site) Settings.contentSource.value = site
        // 换了一页就把顶栏放出来，别让上一页的收起状态带过来
        headerResetToken++
    }

    CompositionLocalProvider(
        LocalSourcePager provides handle,
        LocalQuickPageActions provides pageActions,
        LocalSourcePagerScrollToTop provides pagerScrollToTop,
    ) {
        com.hippo.ehviewer.ui.screen.SearchBarScreen(
            onApplySearch = { query ->
                if (query.isNotBlank()) {
                    navigator.openUnifiedSearch(Sites.keyOf(order[pagerState.currentPage]), query)
                }
            },
            expanded = false,
            onExpandedChange = {},
            title = null,
            searchFieldHint = stringResource(R.string.search_placeholder),
            // 左上角不再放汉堡：用户 12-12 下午明确说「别放左上角」，抽屉改走左边缘
            showMenuButton = false,
            // 顶栏这条只当入口：点它进独立搜索页（目标/排序/历史），照 PicaComic 的结构
            onOpenSearchPage = { navigator.navigate(SearchPageScreenDestination()) },
            collapseResetKey = headerResetToken,
            // 顶栏两行：源标签条 + 当前源自己的二级页（订阅/热门/排行/收藏…）。
            // 二级页原来是抽屉里的「更多」弹窗，得先选源再选页；现在跟着当前页走。
            topStrip = {
                Column {
                    SourceTabStrip()
                    key(current) {
                        SourceSubTabStrip(
                            tabs[current],
                            selections[current].value,
                            { key ->
                                if (key != selections[current].value) {
                                    selections[current].value = key
                                    headerResetToken++
                                }
                            },
                        )
                    }
                }
            },
        ) { padding ->
            Box(modifier.fillMaxSize()) {
                CompositionLocalProvider(
                    LocalSourcePagerHostPadding provides padding,
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 0,
                    ) { page ->
                        AnimatedVisibility(
                            visible = true,
                            enter = EnterTransition.None,
                            exit = ExitTransition.None,
                        ) {
                            val section = selections[page].value
                            val distance = remember(section) { androidx.compose.animation.core.Animatable(8f) }
                            LaunchedEffect(section) {
                                distance.animateTo(0f, tween(140, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
                            }
                            Box(Modifier.fillMaxSize().offset { androidx.compose.ui.unit.IntOffset(0, distance.value.dp.roundToPx()) }) {
                                holder.SaveableStateProvider(section) {
                                    CompositionLocalProvider(
                                        LocalSectionKey provides section,
                                    ) {
                                        when (section) {
                                            "eh-subscription" -> SubscriptionScreen(navigator)
                                            "eh-popular" -> WhatshotScreen(navigator)
                                            "eh-toplist" -> ToplistScreen(navigator)
                                            "eh-favorites" -> FavouritesScreen(navigator)
                                            "nh-home" -> NhentaiListScreen(navigator = navigator, args = NhentaiListArgs())
                                            "nh-popular" -> NhentaiListScreen(navigator = navigator, args = NhentaiListArgs(NhentaiApi.MODE_POPULAR))
                                            "nh-favorites" -> NhentaiListScreen(navigator = navigator, args = NhentaiListArgs(NhentaiApi.MODE_FAVORITES))
                                            "nh-tags" -> NhentaiTagsScreen(navigator)
                                            "hitomi-home" -> HitomiListScreen(navigator, HitomiListArgs(HITOMI_MODE_LATEST))
                                            "hitomi-popular" -> HitomiListScreen(navigator, HitomiListArgs(HITOMI_MODE_POPULAR))
                                            "htmanga-home" -> HtmangaListScreen(navigator = navigator, args = HtmangaListArgs())
                                            "jm-home" -> JmListScreen(navigator = navigator)
                                            "jm-favorites" -> JmFavoriteScreen(navigator)
                                            "picacg-home" -> PicacgListScreen(navigator, PicacgListArgs())
                                            "picacg-category" -> PicacgListScreen(navigator, PicacgListArgs(PICACG_MODE_CATEGORY))
                                            "picacg-popular" -> PicacgListScreen(navigator, PicacgListArgs(PICACG_MODE_POPULAR))
                                            "picacg-favorites" -> PicacgListScreen(navigator, PicacgListArgs(PICACG_MODE_FAVORITES))
                                            else -> HomePageScreen(navigator)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 右下角功能菜单：历史/收藏/下载/设置 的唯一入口（用户 12-15：取消左抽屉）。
                // 本页操作（随机/刷新/跳页/末页）由当前列表页注册到 pageActions，排在固定入口前面；
                // 固定入口在列表末尾，单列时最靠下、最靠近主按钮（QuickMenu 统一拼顺序）。
                QuickMenu(
                    scope = scope,
                    // 顶栏（搜索条 + 源标签 + 二级栏目）下方才是菜单可用的高度：
                    // 720×1280 小屏 9 项若从整屏底部往上排，5 行会顶进顶栏被压住、点不到（质检 12-16 实测）。
                    modifier = Modifier.align(Alignment.BottomEnd).padding(top = padding.calculateTopPadding()),
                    goItems = listOf(
                        QuickMenuItem(Icons.Default.History, stringResource(R.string.history)) {
                            navigator.navigate(UnifiedHistoryScreenDestination)
                        },
                        QuickMenuItem(Icons.Outlined.FavoriteBorder, stringResource(R.string.favourite)) {
                            navigator.navigate(UnifiedFavoritesScreenDestination)
                        },
                        QuickMenuItem(Icons.Outlined.FileDownload, stringResource(R.string.downloads)) {
                            navigator.navigate(DownloadsScreenDestination)
                        },
                        QuickMenuItem(Icons.Default.Settings, stringResource(R.string.settings)) {
                            navigator.navigate(SettingsScreenDestination)
                        },
                    ),
                    pageItems = pageActions.value,
                    extraItems = listOf(
                        QuickMenuItem(Icons.Default.Category, stringResource(R.string.category_page)) {
                            navigator.navigate(CategoryPageScreenDestination)
                        },
                    ),
                )
            }
        }
    }
}
