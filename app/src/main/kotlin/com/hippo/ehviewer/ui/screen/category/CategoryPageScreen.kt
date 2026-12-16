package com.hippo.ehviewer.ui.screen.category

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.destinations.AccountsScreenDestination
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.main.SOURCE_PAGER_ORDER
import com.hippo.ehviewer.ui.main.SiteAccent
import com.hippo.ehviewer.ui.main.sourceLabelOf
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 分类页（用户 12-16 需求；皮匠 CATEGORY-PAGE §2；数据来自渔夫的 [CategoryCatalogLoader]）。
 *
 * 独立页：顶栏返回 + 标题「分类」→ 六源 tab（默认当前源，可点选）+ 内容区横向分页（左右滑切相邻源，
 * 顶栏固定不跟屏滑；用户 12-16 23:39 反馈）→ 分组标题 + 标签自动换行。
 * 点标签经 [openCategoryTag] 进该源结果页；返回后同一源、同一滚动位置，已加载数据不重请求。
 * 切源只动本页 pagerState：不改 Settings.contentSource，也不压导航返回栈。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.CategoryPageScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val vm: CategoryViewModel = viewModel { CategoryViewModel() }
    val startSite = remember { Settings.contentSource.value }
    val startIndex = remember(startSite) {
        SOURCE_PAGER_ORDER.indexOf(if (startSite in SOURCE_PAGER_ORDER) startSite else Sites.EH).coerceAtLeast(0)
    }
    // 内容区按首页六源顺序横向分页：手指从标签或空白处左右滑都会切到相邻源；
    // rememberPagerState 自己走 rememberSaveable，去结果页再返回会回到原来源。
    val pagerState = rememberPagerState(initialPage = startIndex) { SOURCE_PAGER_ORDER.size }
    val scope = rememberCoroutineScope()
    val selectedSite = SOURCE_PAGER_ORDER[pagerState.currentPage.coerceIn(0, SOURCE_PAGER_ORDER.lastIndex)]
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NavigationIcon()
                        Text(
                            text = stringResource(R.string.category_page),
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SourceTabs(
                        selected = selectedSite,
                        dark = dark,
                        onSelect = { site ->
                            val index = SOURCE_PAGER_ORDER.indexOf(site)
                            if (index >= 0 && index != pagerState.targetPage) {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                        },
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    )
                }
            }
        },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) { page ->
            val site = SOURCE_PAGER_ORDER[page]
            key(site) {
                CategorySitePage(vm = vm, site = site, navigator = navigator, dark = dark)
            }
        }
    }
}

/** 单个源的分类内容（横向分页的一页）：加载/空态/未登录/失败/分组标签都在页内，竖滚各自独立。 */
@Composable
private fun CategorySitePage(
    vm: CategoryViewModel,
    site: Int,
    navigator: DestinationsNavigator,
    dark: Boolean,
) {
    val state = vm.state(site)
    LaunchedEffect(site) { vm.load(site) }
    val saved = vm.scrollOf(site)
    val listState = rememberLazyListState(saved?.first ?: 0, saved?.second ?: 0)
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> vm.saveScroll(site, index, offset) }
    }
    val density = LocalDensity.current
    val screenWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val maxTagWidth = (screenWidth - 32.dp).coerceAtMost(300.dp)
    when {
        state == null || state.phase == CategoryViewModel.Phase.Loading ->
            CategoryLoading(Modifier.fillMaxSize())
        state.phase == CategoryViewModel.Phase.Error -> CategoryMessage(
            modifier = Modifier.fillMaxSize(),
            title = "分类加载失败",
            hint = "检查网络后重试" + (state.error?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: ""),
            action = "重试",
            onAction = { vm.load(site, force = true) },
        )
        state.catalog.groups.none { it.tags.isNotEmpty() } -> CategoryMessage(
            modifier = Modifier.fillMaxSize(),
            title = if (state.catalog.requiresLogin) "登录后才能看这个源的分类" else "这个源还没有分类",
            hint = state.catalog.note ?: "看看其他源，或去搜索找内容",
            action = if (state.catalog.requiresLogin) "去登录" else null,
            onAction = { navigator.navigate(AccountsScreenDestination) },
        )
        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        ) {
            if (state.catalog.requiresLogin) {
                item(key = "login-banner") {
                    CategoryLoginBanner { navigator.navigate(AccountsScreenDestination) }
                }
            }
            state.catalog.note?.let { note ->
                item(key = "note") {
                    Text(
                        text = note,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
            val hasHeader = state.catalog.requiresLogin || state.catalog.note != null
            state.catalog.groups.forEachIndexed { gi, group ->
                if (group.tags.isNotEmpty()) {
                    item(key = "g-$gi-${group.title}") {
                        CategoryGroupBlock(
                            group = group,
                            isFirst = gi == 0 && !hasHeader,
                            maxTagWidth = maxTagWidth,
                            dark = dark,
                            onTagClick = { tag -> navigator.openCategoryTag(tag) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceTabs(selected: Int, dark: Boolean, onSelect: (Int) -> Unit) {
    val listState = rememberLazyListState()
    val index = SOURCE_PAGER_ORDER.indexOf(selected).coerceAtLeast(0)
    LaunchedEffect(selected) {
        runCatching { listState.animateScrollToItem((index - 1).coerceAtLeast(0)) }
    }
    val density = LocalDensity.current
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(count = SOURCE_PAGER_ORDER.size) { i ->
            val site = SOURCE_PAGER_ORDER[i]
            val isSelected = site == selected
            val accent = tabAccent(site, dark)
            val interaction = remember(site) { MutableInteractionSource() }
            val textColor by animateColorAsState(
                targetValue = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(180),
                label = "categoryTabText",
            )
            var textWidthPx by remember(site) { mutableIntStateOf(0) }
            val underlineWidth = with(density) { textWidthPx.toDp() } + 8.dp
            Column(
                modifier = Modifier.fillMaxHeight().clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { if (!isSelected) onSelect(site) },
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = sourceLabelOf(site),
                    fontSize = 15.sp,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    letterSpacing = 0.2.sp,
                    color = textColor,
                    maxLines = 1,
                    onTextLayout = { textWidthPx = it.size.width },
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(underlineWidth)
                        .height(3.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(if (isSelected) accent else Color.Transparent),
                )
            }
        }
    }
}

private fun tabAccent(site: Int, dark: Boolean): Color = if (dark) {
    SiteAccent.of(site)
} else {
    // 浅色态降明度版（皮匠 CATEGORY-PAGE §2.3 色表，对浅底 ≥ 4.5）
    when (site) {
        Sites.EH -> Color(0xFF9A5F10)
        Sites.NHENTAI -> Color(0xFFB23359)
        Sites.HITOMI -> Color(0xFF2C7A8F)
        Sites.HTMANGA -> Color(0xFF2F7D57)
        Sites.PICACG -> Color(0xFF96379A)
        Sites.JM -> Color(0xFF5B49A8)
        else -> Color(0xFF9A5F10)
    }
}

@Composable
private fun CategoryGroupBlock(
    group: CategoryGroup,
    isFirst: Boolean,
    maxTagWidth: Dp,
    dark: Boolean,
    onTagClick: (CategoryTag) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(if (isFirst) 16.dp else 24.dp))
        Text(
            text = group.title,
            fontSize = 18.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            group.tags.forEach { tag ->
                CategoryTagChip(tag = tag, maxWidth = maxTagWidth, dark = dark) { onTagClick(tag) }
            }
        }
    }
}

@Composable
private fun CategoryTagChip(tag: CategoryTag, maxWidth: Dp, dark: Boolean, onClick: () -> Unit) {
    val interaction = remember(tag) { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressedColor = if (dark) Color(0xFF2E2A30) else Color(0xFFEDE2E5)
    val bg by animateColorAsState(
        targetValue = if (pressed) pressedColor else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(110),
        label = "categoryTagBg",
    )
    Row(
        modifier = Modifier
            .height(40.dp)
            .widthIn(max = maxWidth)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = tag.label,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CategoryLoginBanner(onLogin: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "未登录：先显示常见分类，登录后以账号里的分类为准",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onLogin) {
            Text("去登录", fontSize = 13.sp)
        }
    }
}

@Composable
private fun CategoryLoading(modifier: Modifier = Modifier) {
    var showSkeleton by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(150)
        showSkeleton = true
    }
    if (showSkeleton) CategorySkeleton(modifier) else Box(modifier)
}

@Composable
private fun CategorySkeleton(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier = modifier.padding(horizontal = 16.dp).padding(top = 16.dp)) {
        repeat(3) {
            Box(Modifier.width(120.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).background(color))
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(96.dp, 72.dp, 120.dp, 84.dp).forEach { w ->
                    Box(Modifier.width(w).height(40.dp).clip(RoundedCornerShape(999.dp)).background(color))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CategoryMessage(
    modifier: Modifier = Modifier,
    title: String,
    hint: String,
    action: String?,
    onAction: () -> Unit,
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Category,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(title, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(hint, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Text(action)
            }
        }
    }
}
