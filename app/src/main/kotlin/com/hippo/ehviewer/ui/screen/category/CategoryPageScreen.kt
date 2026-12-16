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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.hippo.ehviewer.ui.destinations.JmListScreenDestination
import com.hippo.ehviewer.ui.destinations.PicacgListScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.main.SOURCE_PAGER_ORDER
import com.hippo.ehviewer.ui.main.SiteAccent
import com.hippo.ehviewer.ui.main.sourceLabelOf
import com.hippo.ehviewer.ui.screen.picacg.PICACG_MODE_CATEGORY
import com.hippo.ehviewer.ui.screen.picacg.PicacgListArgs
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.delay

/**
 * 分类页（用户 12-16 需求；皮匠 CATEGORY-PAGE §2）。
 *
 * 独立页：顶栏返回 + 标题「分类」→ 六源 tab（默认当前源，可点选可横滑）→ 分组标题 + 标签自动换行。
 * 点标签进该源结果页；返回后同一源、同一滚动位置，已加载数据不重请求。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.CategoryPageScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val vm: CategoryViewModel = viewModel { CategoryViewModel() }
    val startSite = remember { Settings.contentSource.value }
    var selectedSite by rememberSaveable {
        mutableIntStateOf(if (startSite in SOURCE_PAGER_ORDER) startSite else Sites.EH)
    }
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
                    SourceTabs(selected = selectedSite, dark = dark, onSelect = { selectedSite = it })
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    )
                }
            }
        },
    ) { padding ->
        key(selectedSite) {
            val state = vm.state(selectedSite)
            LaunchedEffect(selectedSite) { vm.load(selectedSite) }
            val saved = vm.scrollOf(selectedSite)
            val listState = rememberLazyListState(saved?.first ?: 0, saved?.second ?: 0)
            LaunchedEffect(listState) {
                snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                    .collect { (index, offset) -> vm.saveScroll(selectedSite, index, offset) }
            }
            val density = LocalDensity.current
            val screenWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
            val maxTagWidth = (screenWidth - 32.dp).coerceAtMost(300.dp)
            when {
                state == null -> CategoryLoading(Modifier.fillMaxSize().padding(padding))
                state.phase == CategoryViewModel.Phase.Loading -> CategoryLoading(Modifier.fillMaxSize().padding(padding))
                state.phase == CategoryViewModel.Phase.NeedsLogin -> CategoryMessage(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    title = "登录后才能看这个源的分类",
                    hint = "登录后这里会列出该站的全部分组标签",
                    action = "去登录",
                    onAction = { navigator.navigate(AccountsScreenDestination) },
                )
                state.phase == CategoryViewModel.Phase.Error -> CategoryMessage(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    title = "分类加载失败",
                    hint = "检查网络后重试" + (state.error?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: ""),
                    action = "重试",
                    onAction = { vm.load(selectedSite, force = true) },
                )
                state.data.groups.none { it.tags.isNotEmpty() } -> CategoryMessage(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    title = "这个源还没有分类",
                    hint = "看看其他源，或去搜索找内容",
                    action = null,
                    onAction = {},
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                ) {
                    if (state.data.shortcuts.isNotEmpty()) {
                        item(key = "shortcuts") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 4.dp),
                            ) {
                                state.data.shortcuts.forEach { shortcut ->
                                    CategoryShortcutPill(shortcut.label) {
                                        navigator.openCategoryTag(selectedSite, shortcut.query)
                                    }
                                }
                            }
                        }
                    }
                    state.data.groups.forEachIndexed { gi, group ->
                        if (group.tags.isNotEmpty()) {
                            item(key = "g-$gi-${group.title}") {
                                CategoryGroupBlock(
                                    group = group,
                                    isFirst = gi == 0 && state.data.shortcuts.isEmpty(),
                                    maxTagWidth = maxTagWidth,
                                    dark = dark,
                                    onTagClick = { tag -> navigator.openCategoryTag(selectedSite, tag.query) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 点标签进该源结果页：禁漫走自己的列表页，其余五源走单源结果页（only=true）。 */
private fun DestinationsNavigator.openCategoryTag(site: Int, query: String) {
    when (site) {
        Sites.JM -> navigate(JmListScreenDestination(category = query))
        Sites.PICACG -> navigate(
            PicacgListScreenDestination(
                args = PicacgListArgs(mode = PICACG_MODE_CATEGORY, category = query),
            ),
        )
        else -> navigate(
            SourceResearchScreenDestination(
                source = Sites.keyOf(site),
                query = query,
                only = true,
            ),
        )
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
private fun CategoryShortcutPill(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (pressed) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        animationSpec = tween(110),
        label = "categoryShortcutBg",
    )
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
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
