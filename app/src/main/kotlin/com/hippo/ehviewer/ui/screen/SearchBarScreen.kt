package com.hippo.ehviewer.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarDefaults.InputField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ehviewer.core.database.dao.SearchDao
import com.ehviewer.core.database.model.Search
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.TagNamespace
import com.ehviewer.core.ui.util.ifNotNullThen
import com.ehviewer.core.ui.util.ifTrueThen
import com.ehviewer.core.ui.util.thenIf
import com.hippo.ehviewer.EhApplication.Companion.searchDatabase
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.client.EhTagDatabase
import com.hippo.ehviewer.collectAsState
import com.hippo.ehviewer.ui.LocalNavDrawerState
import com.hippo.ehviewer.ui.common.HeaderCollapseStage
import com.hippo.ehviewer.ui.common.HeaderCollapseState
import com.hippo.ehviewer.ui.destinations.ImageSearchScreenDestination
import com.hippo.ehviewer.ui.main.LocalSourcePagerHostPadding
import com.hippo.ehviewer.ui.tools.DialogState
import com.hippo.ehviewer.ui.tools.awaitConfirmationOrCancel
import com.hippo.ehviewer.ui.tools.rememberCompositionActiveState
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import moe.tarsin.navigate

fun interface SuggestionProvider {
    suspend fun providerSuggestions(text: String): List<Suggestion>
}

abstract class Suggestion {
    abstract val keyword: String
    open val hint: String? = null
    abstract fun onClick()
    open val canDelete: Boolean = false
    open val canOpenDirectly: Boolean = false
}

suspend fun SearchDao.suggestions(prefix: String, limit: Int) = (if (prefix.isBlank()) list(limit) else rawSuggestions(prefix, limit))

@Composable
context(_: DialogState, _: DestinationsNavigator)
fun SearchBarScreen(
    onApplySearch: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    title: String?,
    searchFieldHint: String,
    searchFieldState: TextFieldState = rememberTextFieldState(),
    suggestionProvider: SuggestionProvider? = null,
    localSearch: Boolean = true,
    searchBarOffsetY: () -> Int = { 0 },
    trailingIcon: @Composable () -> Unit = {},
    /** 折叠态搜索条左侧的额外入口（例如多选态的退出按钮）；展开态仍用返回箭头。 */
    collapsedLeadingIcon: (@Composable () -> Unit)? = null,
    /** 搜索展开态右侧的额外按钮（快速搜索之类），折叠态不占位——搜索条要极简。 */
    expandedTrailing: @Composable () -> Unit = {},
    /** 搜索条下方常驻的一行（源标签条）。传了就计入顶部占位高度，列表不会被压住。 */
    topStrip: (@Composable () -> Unit)? = null,
    filter: @Composable (() -> Unit)? = null,
    /** 折叠态左侧要不要汉堡。连页宿主关掉它，抽屉改由左边缘滑动/把手打开（用户：别放左上角）。 */
    showMenuButton: Boolean = true,
    /**
     * 传了就把折叠态搜索条做成一个「按钮」：点它进独立搜索页，不在顶栏里直接打字。
     *
     * 用户 12-13 指着 PicaComic 的搜索页说照那个做——搜索页里有目标（选源）、排序、历史搜索，
     * 顶栏这条只当入口。
     */
    onOpenSearchPage: (() -> Unit)? = null,
    /** 传了就支持下拉刷新（搜索条右上角不再放刷新按钮，用户 12-12 的要求）。 */
    onRefresh: (() -> Unit)? = null,
    isRefreshing: Boolean = false,
    /** 切源/切栏目/回顶时翻转，强制把两级顶栏一起放出来。 */
    collapseResetKey: Any? = null,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    var mSuggestionList by remember { mutableStateOf(emptyList<Suggestion>()) }
    val mSearchDatabase = searchDatabase.searchDao()
    val scope = rememberCoroutineScope { Dispatchers.IO }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputFocusRequester = remember { FocusRequester() }
    val animateItems by Settings.animateItems.collectAsState()

    class TagSuggestion(
        override val hint: String?,
        override val keyword: String,
    ) : Suggestion() {
        override fun onClick() {
            val query = searchFieldState.text.toString()
            val (index, keyword) = if (localSearch) {
                query.lastIndexOf(' ') to
                    "${keyword.substringAfter(':')} "
            } else {
                query.lastIndexOfAny(TagTerminators) to
                    if (keyword.endsWith(':')) keyword else "${wrapTagKeyword(keyword)} "
            }
            val keywords = if (index == -1) {
                keyword
            } else {
                "${query.substring(0, index + 1).trimEnd()} $keyword"
            }
            searchFieldState.setTextAndPlaceCursorAtEnd(keywords)
        }
    }

    class KeywordSuggestion(
        override val keyword: String,
    ) : Suggestion() {
        override val canDelete = true
        override fun onClick() {
            searchFieldState.setTextAndPlaceCursorAtEnd(keyword)
        }
    }

    fun mergedSuggestionFlow(): Flow<Suggestion> = with(context) {
        flow {
            val query = searchFieldState.text.toString()
            suggestionProvider?.run { providerSuggestions(query).forEach { emit(it) } }
            mSearchDatabase.suggestions(query, 128).forEach { emit(KeywordSuggestion(it)) }
            val index = if (localSearch) query.lastIndexOf(' ') else query.lastIndexOfAny(TagTerminators)
            val keyword = query.substring(index + 1).trimStart()
            if (keyword.isNotEmpty()) {
                EhTagDatabase.suggestion(keyword, Settings.showTagTranslations.value).take(50)
                    .forEach { emit(TagSuggestion(it.hint, it.tag)) }
            }
        }
    }

    suspend fun updateSuggestions() {
        mSuggestionList = mergedSuggestionFlow().toList()
    }

    if (expanded) {
        LaunchedEffect(Unit) {
            snapshotFlow { searchFieldState.text }.collectLatest {
                updateSuggestions()
            }
        }
    }

    fun hideSearchView() {
        onExpandedChange(false)
    }

    fun onApplySearch() {
        // May have invalid whitespaces if pasted from clipboard, replace them with spaces
        val query = searchFieldState.text.trim().replace(WhitespaceRegex, " ")
        if (query.isNotEmpty()) {
            scope.launch {
                mSearchDatabase.deleteQuery(query)
                val search = Search(System.currentTimeMillis(), query)
                mSearchDatabase.insert(search)
            }
        }
        onApplySearch(query)
    }

    fun deleteKeyword(keyword: String) {
        scope.launch {
            awaitConfirmationOrCancel(confirmText = R.string.delete) {
                Text(text = stringResource(id = R.string.delete_search_history, keyword))
            }
            mSearchDatabase.deleteQuery(keyword)
            updateSuggestions()
        }
    }

    // 连页宿主模式：顶栏和标签条由 SourcePager 统一画一份，页面只交出内容。
    // 这样左右滑切的只有内容，搜索条和标签条不会跟着整页滑走（用户 12-12 下午的投诉）。
    val hostedPadding = LocalSourcePagerHostPadding.current
    if (hostedPadding != null) {
        if (onRefresh == null) {
            content(hostedPadding)
        } else {
            // 指示器别画在屏幕最顶上：hosted 模式下这一层是铺满全屏的，顶栏由 SourcePager 画在最上面，
            // 不往下垫一层就会被搜索条和标签条盖住（1.0.172 能刷但看不到圈的一部分原因）。
            val pullState = rememberPullToRefreshState()
            val indicatorTop = hostedPadding.calculateTopPadding()
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
                state = pullState,
                indicator = {
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pullState,
                        isRefreshing = isRefreshing,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = indicatorTop),
                    )
                },
            ) {
                content(hostedPadding)
            }
        }
        return
    }

    // 顶栏是列流里的一块，不是浮层：它的高度自己随两级收起动画一起收缩，列表接在它下面。
    // 第一级收搜索条（源标签与二级栏目保留），第二级再收源标签与二级栏目；轻微上滑两级一起回来。
    val density = LocalDensity.current
    val searchSlotHeight = SearchBarFieldHeight
    val searchSlotPx = with(density) { searchSlotHeight.roundToPx() }
    val collapseTracker = remember(density) {
        HeaderCollapseState(
            firstCollapseThreshold = with(density) { 24.dp.toPx() },
            secondCollapseThreshold = with(density) { 24.dp.toPx() },
            revealThreshold = with(density) { 16.dp.toPx() },
        )
    }
    var collapseStage by remember { mutableStateOf(HeaderCollapseStage.Expanded) }
    fun resetHeader() {
        collapseTracker.reset()
        collapseStage = HeaderCollapseStage.Expanded
    }
    val currentExpanded = rememberUpdatedState(expanded)
    val headerScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!currentExpanded.value) {
                    val delta = -consumed.y // 正值 = 列表向下滚（手指向上）
                    if (delta != 0f) {
                        val next = collapseTracker.onScroll(delta)
                        if (next != collapseStage) collapseStage = next
                    }
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(expanded) {
        if (expanded) resetHeader()
    }
    LaunchedEffect(expanded) {
        if (expanded) {
            // 从折叠胶囊展开后主动把焦点交给 M3 SearchBar 的输入框，键盘才能立刻输入。
            withFrameNanos { }
            runCatching { inputFocusRequester.requestFocus() }
        }
    }
    LaunchedEffect(collapseResetKey) { resetHeader() }
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) resetHeader()
    }
    val searchCollapseState = animateFloatAsState(
        targetValue = if (collapseStage == HeaderCollapseStage.Expanded) 0f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "searchCollapse",
    )
    val stripCollapseState = animateFloatAsState(
        targetValue = if (collapseStage == HeaderCollapseStage.AllCollapsed) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "stripCollapse",
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 状态栏区 + 搜索条占位 + 标签条整块一个不透明底色，
                        // 滚动时下面的卡片不可能再从任何一条缝里透出来。
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                    // 关键：内容按「无限高」测量拿到真实高度（标签条的高度不用猜、也不会被父约束压扁），
                    // 然后只报告收缩后的高度并整体上移——高度是真的在变，
                    // 列表的 contentPadding 跟着变，收起后内容能补位，不留空白带。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val content = measurable.measure(
                                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                                )
                                val actualSearchPx = searchSlotPx.coerceAtMost(content.height)
                                val stripPx = (content.height - actualSearchPx).coerceAtLeast(0)
                                val shift = (
                                    searchCollapseState.value * actualSearchPx +
                                        stripCollapseState.value * stripPx
                                    ).roundToInt().coerceIn(0, content.height)
                                layout(content.width, content.height - shift) {
                                    content.place(0, -shift)
                                }
                            },
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Placeholder, fill immutable SearchBar padding
                            Spacer(modifier = Modifier.height(searchSlotHeight))
                            if (topStrip != null) {
                                Column(modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)) {
                                    topStrip()
                                }
                            }
                        }
                    }
                }
            },
            floatingActionButton = floatingActionButton,
            content = { padding ->
                Box(modifier = Modifier.fillMaxSize().nestedScroll(headerScrollConnection)) {
                    if (onRefresh == null) {
                        content(padding)
                    } else {
                        // 下拉刷新包在这里：六个列表页共用一份，页面里不用各写一遍
                        val pullState = rememberPullToRefreshState()
                        val indicatorTop = padding.calculateTopPadding()
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = onRefresh,
                            modifier = Modifier.fillMaxSize(),
                            state = pullState,
                            indicator = {
                                PullToRefreshDefaults.LoadingIndicator(
                                    state = pullState,
                                    isRefreshing = isRefreshing,
                                    modifier = Modifier.align(Alignment.TopCenter).padding(top = indicatorTop),
                                )
                            },
                        ) {
                            content(padding)
                        }
                    }
                }
            },
        )
        // https://issuetracker.google.com/337191298
        // Workaround for can't exit SearchBar due to refocus in non-touch mode
        Box(Modifier.size(1.dp).focusable())
        val activeState = rememberCompositionActiveState()
        val pillModifier = Modifier
            .align(Alignment.TopCenter)
            .thenIf(!expanded) {
                // 第一级收起：搜索条向上滑出并淡出，源标签与二级栏目先保留
                graphicsLayer {
                    val collapse = searchCollapseState.value.coerceIn(0f, 1f)
                    alpha = 1f - collapse
                    translationY = -collapse * searchSlotPx
                }
            }
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
        if (!expanded) {
            // 折叠态统一成一个入口胶囊（和首页一致）：标题完整显示，不再受 M3 折叠最小高度挤压。
            // 配了独立搜索页就跳过去；否则就地展开下面的 M3 SearchBar 并聚焦输入。
            Row(
                modifier = pillModifier
                    // 状态栏 inset 必须在 .height 之前：写在 height 之后会被当成节点内部的 padding，
                    // 胶囊仍旧贴着屏幕顶端画，只有下半截露出来（用户 12-13 报的「搜索条被切一半」）。
                    .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                    .widthIn(max = (maxWidth - SearchBarHorizontalPadding * 2).coerceAtMost(M3SearchBarMaxWidth))
                    .fillMaxWidth()
                    .height(SearchBarFieldHeight)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable {
                        val open = onOpenSearchPage
                        if (open != null) open() else onExpandedChange(true)
                    }
                    .padding(
                        start = if (collapsedLeadingIcon != null) 4.dp else 20.dp,
                        end = 8.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (collapsedLeadingIcon != null) {
                    // 多选态等折叠入口：放进胶囊左侧，仍可独立点击（例如退出多选）。
                    collapsedLeadingIcon.invoke()
                } else {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    // 已生效搜索词优先（History/Downloads 等页收起后仍看得到过滤条件），
                    // 其次页面标题（标签/查询词），最后落到共用占位「搜索 / 链接 / ID」。
                    text = collapsedSearchLabel(
                        searchText = searchFieldState.text.toString(),
                        title = title,
                        hint = searchFieldHint,
                    ),
                    modifier = Modifier.weight(1f),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                trailingIcon()
            }
        } else {
            SearchBar(
                modifier = Modifier.align(Alignment.TopCenter)
                    // 与上面的 onOpenSearchPage 分支同理：状态栏 inset 必须在 height 之前，
                    // 否则浮层贴着屏幕顶端、搜索框被状态栏压住。M3 SearchBar 自带 inset 关掉，统一由这里处理。
                    .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
                windowInsets = WindowInsets(0, 0, 0, 0),
                inputField = {
                    InputField(
                        state = searchFieldState,
                        onSearch = {
                            hideSearchView()
                            onApplySearch()
                        },
                        expanded = expanded,
                        onExpandedChange = onExpandedChange,
                        modifier = Modifier
                            .widthIn(max = (maxWidth - SearchBarHorizontalPadding * 2).coerceAtMost(M3SearchBarMaxWidth))
                            .fillMaxWidth()
                            .focusRequester(inputFocusRequester),
                        placeholder = {
                            val contentActive by activeState.state
                            val text = title.takeUnless { expanded || contentActive } ?: searchFieldHint
                            Text(text, overflow = TextOverflow.Ellipsis, maxLines = 1)
                        },
                        leadingIcon = {
                            if (expanded) {
                                IconButton(onClick = { hideSearchView() }) {
                                    Icon(Icons.AutoMirrored.Default.ArrowBack, contentDescription = null)
                                }
                            } else {
                                collapsedLeadingIcon?.invoke()
                            }
                        },
                        trailingIcon = {
                            if (expanded) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // 展开态的「去搜」：有些输入法不把回车交回来，留一个明确的执行入口
                                    if (searchFieldState.text.isNotEmpty()) {
                                        // 与键盘回车走同一条路径：先收起搜索框再提交，用户立刻看到结果列表
                                        IconButton(onClick = {
                                            hideSearchView()
                                            onApplySearch()
                                        }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Default.ArrowForward,
                                                contentDescription = stringResource(id = R.string.search_go),
                                            )
                                        }
                                    }
                                    expandedTrailing()
                                    AnimatedContent(targetState = searchFieldState.text.isNotEmpty()) { hasText ->
                                        if (hasText) {
                                            IconButton(onClick = {
                                                searchFieldState.clearText()
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                            }) {
                                                Icon(Icons.Default.Close, contentDescription = null)
                                            }
                                        } else {
                                            IconButton(onClick = { navigate(ImageSearchScreenDestination) }) {
                                                Icon(Icons.Default.ImageSearch, contentDescription = null)
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row {
                                    trailingIcon()
                                }
                            }
                        },
                    )
                },
                expanded = expanded,
                onExpandedChange = onExpandedChange,
            ) {
                activeState.Anchor()
                filter?.invoke()
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues(),
                ) {
                    // Workaround for prepending before the first item
                    item {}
                    items(mSuggestionList, key = { it.keyword.hashCode() * 31 + it.canDelete.hashCode() }) {
                        ListItem(
                            supportingContent = it.hint.ifNotNullThen { Text(text = it.hint!!) },
                            leadingContent = it.canOpenDirectly.ifTrueThen {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Default.MenuBook,
                                    contentDescription = null,
                                )
                            },
                            trailingContent = it.canDelete.ifTrueThen {
                                IconButton(onClick = { deleteKeyword(it.keyword) }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = null,
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { it.onClick() }.thenIf(animateItems) { animateItem() },
                            content = { Text(text = it.keyword) },
                        )
                    }
                }
            }
        }
    }
}

fun wrapTagKeyword(keyword: String, translate: Boolean = false): String = run {
    val tag = keyword.substringAfter(':')
    val prefix = keyword.dropLast(tag.length + 1)
    if (translate) {
        val namespacePrefix = TagNamespace.from(prefix)?.prefix
        val newPrefix = EhTagDatabase.getTranslation(tag = prefix) ?: prefix
        val newTag = EhTagDatabase.getTranslation(namespacePrefix, tag) ?: tag
        "$newPrefix：$newTag"
    } else if (keyword.contains(' ')) {
        "$prefix:\"$tag$\""
    } else {
        "$keyword$"
    }
}

/** 折叠态搜索胶囊的文案优先级：已生效输入 > 页面标题 > 共用占位。 */
internal fun collapsedSearchLabel(searchText: String, title: String?, hint: String): String = searchText.takeIf { it.isNotBlank() } ?: title?.takeIf { it.isNotBlank() } ?: hint

private val TagTerminators = charArrayOf('"', '$')
private val WhitespaceRegex = Regex("\\s+")
private val SearchBarFieldHeight = 48.dp
private val SearchBarHorizontalPadding = 16.dp
private val M3SearchBarMaxWidth = 720.dp
