package com.hippo.ehviewer.ui.screen

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ehviewer.core.database.model.Search
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.EhApplication.Companion.searchDatabase
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.destinations.JmDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.JmListScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.screen.jm.JmDetailArgs
import com.hippo.ehviewer.ui.screen.research.SearchFilterOptions
import com.hippo.ehviewer.ui.screen.research.openUnifiedSearch
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.tarsin.navigate

/**
 * 搜索页（照 PicaComic 的结构）：搜索框 → 目标（选源）→ 该源的排序/筛选 → 历史搜索 → 右下角提交。
 *
 * 与旧的「搜索条下拉建议」的区别：旧的是边打边看建议，搜哪个源全靠默认；
 * 这里把「搜哪个源、按什么排序」放在手边，历史搜索点一下直接搜。
 *
 * 各源能提供哪些排序/语言/分类，统一从 [SearchFilterOptions] 取，页面里不另抄一份
 * （渔夫 12-13 补的能力表就是这一份的唯一来源）。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.SearchPageScreen(
    navigator: DestinationsNavigator,
    initialQuery: String = "",
    /** 进来时预选的目标源（SiteKey 口径；空串＝「全部源」）。从禁漫列表的搜索条进来时带 jm。 */
    initialTarget: String = "",
    /** 进来时预选的排序（各源自己的值；空串＝默认）。列表页带当前排序进来，避免状态「回落」。 */
    initialSort: String = "",
    initialLanguage: String = "",
    /** 逗号分隔的 E 站分类 key。 */
    initialCategories: String = "",
    initialMinStars: Int = 0,
    initialPagesFrom: String = "",
    initialPagesTo: String = "",
    initialIncludeDeleted: Boolean = false,
    /** 从结果页点标题进来改词：关键词没变直接返回，不改写旧结果返回栈。 */
    editingResult: Boolean = false,
    /** 编辑前结果页的 origin，用于「全部源」提交后保持同一个默认源。 */
    editOrigin: String = "",
    /** 编辑前处于「只看禁漫」视图。 */
    editJmOnly: Boolean = false,
) = Screen(navigator) {
    // 导航必须在主线程：写库那步自己 withContext(IO)
    val scope = rememberCoroutineScope()
    val dao = searchDatabase.searchDao()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    val remembered = remember {
        initialSearchPageState(
            initialQuery = initialQuery,
            initialTarget = initialTarget,
            initialSort = initialSort,
            last = SearchPageMemory.last,
            initialLanguage = initialLanguage,
            initialCategories = initialCategories.split(',').filter { it.isNotBlank() }.toSet(),
            initialMinStars = initialMinStars,
            initialPagesFrom = initialPagesFrom,
            initialPagesTo = initialPagesTo,
            initialIncludeDeleted = initialIncludeDeleted,
        )
    }
    var queryValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = remembered.query,
                selection = if (editingResult) {
                    TextRange(0, remembered.query.length)
                } else {
                    TextRange(remembered.query.length)
                },
            ),
        )
    }
    var target by remember { mutableStateOf(SearchTarget.fromSiteKey(remembered.targetSiteKey)) }
    var sort by remember { mutableStateOf(remembered.sort) }
    var language by remember { mutableStateOf(remembered.language) }
    var categories by remember { mutableStateOf(remembered.categories) }
    var minStars by remember { mutableStateOf(remembered.minStars) }
    var pagesFrom by remember { mutableStateOf(remembered.pagesFrom) }
    var pagesTo by remember { mutableStateOf(remembered.pagesTo) }
    var includeDeleted by remember { mutableStateOf(remembered.includeDeleted) }
    var history by remember { mutableStateOf(emptyList<String>()) }
    var expandedHistory by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }

    suspend fun reloadHistory() {
        history = withContext(Dispatchers.IO) { runCatching { dao.list(60) }.getOrDefault(emptyList()) }
    }

    LaunchedEffect(Unit) {
        reloadHistory()
        if (editingResult || initialQuery.isBlank()) {
            if (editingResult) {
                queryValue = queryValue.copy(selection = TextRange(0, queryValue.text.length))
            }
            runCatching { focusRequester.requestFocus() }
        }
    }

    // 换目标就把这个源的筛选复位，免得把 E 站的分类带到禁漫那边
    fun chooseTarget(newTarget: SearchTarget) {
        if (newTarget == target) return
        target = newTarget
        sort = ""
        language = ""
        categories = emptySet()
        minStars = 0
        pagesFrom = ""
        pagesTo = ""
        includeDeleted = false
    }

    fun submit(text: String = queryValue.text) {
        val q = text.trim()
        if (q.isEmpty() || submitting) return
        if (editingResult && isUnchangedEditedQuery(initialQuery, q)) {
            // 关键词没变：直接回原结果页，不发请求、不动旧结果的来源/筛选/滚动位置
            navigator.popBackStack()
            return
        }
        val site = target.siteKey
        val route = resolveSearchSubmit(q, site, sort.ifBlank { "" }) ?: return
        val state = SearchPageMemoryState(
            query = q,
            targetSiteKey = site,
            sort = sort,
            language = language,
            categories = categories,
            minStars = minStars,
            pagesFrom = pagesFrom,
            pagesTo = pagesTo,
            includeDeleted = includeDeleted,
        )
        val sortValue = sort
        val categoriesValue = categories.joinToString(",")
        val languageValue = language
        val minStarsValue = minStars
        val pagesFromValue = pagesFrom.toIntOrNull() ?: 0
        val pagesToValue = pagesTo.toIntOrNull() ?: 0
        val includeDeletedValue = includeDeleted
        queryValue = TextFieldValue(q, TextRange(q.length))
        focusManager.clearFocus()
        submitting = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    runCatching {
                        dao.deleteQuery(q)
                        dao.insert(Search(System.currentTimeMillis(), q))
                    }
                }
                SearchPageMemory.last = state
                val originKey = editOrigin.ifBlank { Sites.keyOf(Settings.contentSource.value) }
                if (editingResult) {
                    // 编辑旧结果后提交：替换栈里的旧结果页，旧结果不留成第二层结果页
                    when (route) {
                        is SearchSubmitRoute.JmDetail -> navigator.navigate(
                            JmDetailScreenDestination(JmDetailArgs(route.albumId)),
                        ) {
                            popUpTo(SourceResearchScreenDestination) { inclusive = true }
                            launchSingleTop = true
                        }
                        is SearchSubmitRoute.AllSources -> navigator.navigate(
                            SourceResearchScreenDestination(source = originKey, query = route.query),
                        ) {
                            popUpTo(SourceResearchScreenDestination) { inclusive = true }
                            launchSingleTop = true
                        }
                        is SearchSubmitRoute.JmList -> {
                            if (editJmOnly && site == SiteKey.JM) {
                                navigator.navigate(
                                    SourceResearchScreenDestination(
                                        source = originKey,
                                        query = route.query,
                                        jmOnly = true,
                                        sort = sortValue,
                                    ),
                                ) {
                                    popUpTo(SourceResearchScreenDestination) { inclusive = true }
                                    launchSingleTop = true
                                }
                            } else {
                                navigator.navigate(
                                    JmListScreenDestination(query = route.query, order = route.order),
                                ) {
                                    popUpTo(SourceResearchScreenDestination) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        }
                        is SearchSubmitRoute.SingleSource -> navigator.navigate(
                            SourceResearchScreenDestination(
                                source = site.orEmpty(),
                                query = route.query,
                                only = true,
                                sort = sortValue,
                                categories = categoriesValue,
                                language = languageValue,
                                minStars = minStarsValue,
                                pagesFrom = pagesFromValue,
                                pagesTo = pagesToValue,
                                includeDeleted = includeDeletedValue,
                            ),
                        ) {
                            popUpTo(SourceResearchScreenDestination) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                } else {
                    // 普通搜索页退出返回栈：从结果/详情返回时直接回主页或列表页，不再落回旧的选源页；
                    // 下次点搜索栏时由 SearchPageMemory 回填这份搜索状态。
                    navigator.popBackStack()
                    when (route) {
                        is SearchSubmitRoute.JmDetail -> navigator.navigate(
                            JmDetailScreenDestination(JmDetailArgs(route.albumId)),
                        )
                        is SearchSubmitRoute.AllSources -> navigator.openUnifiedSearch(
                            Sites.keyOf(Settings.contentSource.value),
                            route.query,
                        )
                        is SearchSubmitRoute.JmList -> {
                            // 禁漫不在 ResearchSource 枚举里（那个枚举在 core，动它会牵 iOS），
                            // 单源关键词搜索直接进它自己的列表页，查询词和排序都带过去。
                            navigator.navigate(
                                JmListScreenDestination(query = route.query, order = route.order),
                            )
                        }
                        is SearchSubmitRoute.SingleSource -> {
                            navigator.navigate(
                                SourceResearchScreenDestination(
                                    source = site.orEmpty(),
                                    query = route.query,
                                    only = true,
                                    sort = sortValue,
                                    categories = categoriesValue,
                                    language = languageValue,
                                    minStars = minStarsValue,
                                    pagesFrom = pagesFromValue,
                                    pagesTo = pagesToValue,
                                    includeDeleted = includeDeletedValue,
                                ),
                            )
                        }
                    }
                }
            } finally {
                submitting = false
            }
        }
    }

    val siteKey = target.siteKey
    val sorts = remember(siteKey) { siteKey?.let { SearchFilterOptions.sortOf(it) } ?: emptyList() }
    val languages = remember(siteKey) { siteKey?.let { SearchFilterOptions.languagesOf(it) } ?: emptyList() }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 自绘顶栏必须自己吃状态栏 inset：Scaffold 不会替你加，
                    // 漏了就是搜索框顶到最上面被时钟压住（用户 12-13 11:14 的截图）。
                    .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                SearchField(
                    query = queryValue,
                    onQueryChange = { queryValue = it },
                    onSubmit = { submit() },
                    onBack = { navigator.popBackStack() },
                    focusRequester = focusRequester,
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { submit() }) {
                Icon(imageVector = Icons.Default.Search, contentDescription = "搜索")
            }
        },
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.padding(contentPadding).fillMaxSize(),
            // 底部给浮动的提交按钮让位：不留这一档，最后一屏的 chip 会压在按钮下面
            contentPadding = PaddingValues(bottom = 132.dp),
        ) {
            item {
                SectionTitle("目标")
                TargetChips(target = target) { chooseTarget(it) }
            }
            if (sorts.isNotEmpty()) {
                item {
                    SectionTitle("排序")
                    ChipRows(sorts, { sort == it }) { sort = if (sort == it) "" else it }
                }
            }
            if (languages.isNotEmpty()) {
                item {
                    SectionTitle("语言")
                    ChipRows(languages, { language == it }) { language = if (language == it) "" else it }
                }
            }
            if (siteKey == SiteKey.EH) {
                item {
                    SectionTitle("高级选项")
                    ChipRows(
                        SearchFilterOptions.ehCategories.map { it.first to it.second },
                        { it in categories },
                    ) { key ->
                        categories = if (key in categories) categories - key else categories + key
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("最少星级", fontSize = 14.sp)
                        Spacer(Modifier.width(12.dp))
                        (1..5).forEach { star ->
                            val selected = minStars == star
                            Chip("$star", selected, Modifier.padding(end = 8.dp)) {
                                minStars = if (selected) 0 else star
                            }
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("页数", fontSize = 14.sp)
                        Spacer(Modifier.width(12.dp))
                        NumberBox(pagesFrom, { pagesFrom = it }, "从", Modifier.width(88.dp))
                        Spacer(Modifier.width(8.dp))
                        NumberBox(pagesTo, { pagesTo = it }, "到", Modifier.width(88.dp))
                    }
                }
                item {
                    // 单独一行：原来贴在「页数」右边，被右下角提交按钮压住一半，
                    // 点 chip 右半边会直接提交（渔夫 12-13 实测踩到）
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Chip("浏览已删除", includeDeleted, Modifier) { includeDeleted = !includeDeleted }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 18.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("历史搜索", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    if (history.isNotEmpty()) {
                        IconButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { runCatching { dao.clear() } }
                                reloadHistory()
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "清空历史搜索",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            val shown = if (expandedHistory) history else history.take(9)
            items(shown, key = { it }) { item ->
                Text(
                    text = item,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { submit(item) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!expandedHistory && history.size > shown.size) {
                item {
                    Text(
                        text = "查看更多",
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedHistory = true }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    focusRequester: FocusRequester,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
        }
        Box(modifier = Modifier.weight(1f)) {
            if (query.text.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 16.sp,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            )
        }
        IconButton(onClick = onSubmit) {
            Icon(Icons.Default.Search, contentDescription = "搜索")
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 10.dp),
    )
}

/** 一排 chip 按 3 列切行（够用，且不引 FlowRow 的实验 API）。 */
@Composable
private fun ChipRows(
    options: List<Pair<String, String>>,
    isSelected: (String) -> Boolean,
    onToggle: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        options.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { (label, value) ->
                    Chip(
                        label = label,
                        selected = isSelected(value),
                        modifier = Modifier.weight(1f),
                    ) { onToggle(value) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun NumberBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BasicTextField(
            value = value,
            onValueChange = { text -> onChange(text.filter { it.isDigit() }.take(4)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
        )
    }
}

@Composable
private fun TargetChips(target: SearchTarget, onSelect: (SearchTarget) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        SearchTarget.entries.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { item ->
                    Chip(
                        label = item.label,
                        selected = target == item,
                        modifier = Modifier.weight(1f),
                    ) { onSelect(item) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Chip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = fg,
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(text = label, color = fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 目标：全部源 + 六个站。单源搜索走结果页的 only 模式，只拉这一家。 */
private enum class SearchTarget(val label: String, val siteKey: String?) {
    ALL("全部源", null),
    EH("E-Hentai", SiteKey.EH),
    NHENTAI("nhentai", SiteKey.NHENTAI),
    HITOMI("hitomi", SiteKey.HITOMI),
    HTMANGA("绅士漫画", SiteKey.HTMANGA),
    PICACG("哔咔", SiteKey.PICACG),
    JM("禁漫", SiteKey.JM),
    ;

    companion object {
        /** 列表页带进来的 SiteKey → 目标；认不出来退回「全部源」。 */
        fun fromSiteKey(siteKey: String?): SearchTarget = entries.firstOrNull { it.siteKey != null && it.siteKey == siteKey } ?: ALL
    }
}
