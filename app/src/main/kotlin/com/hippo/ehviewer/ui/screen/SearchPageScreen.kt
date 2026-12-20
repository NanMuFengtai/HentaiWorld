package com.hippo.ehviewer.ui.screen

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ehviewer.core.database.model.Search
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.EhApplication.Companion.searchDatabase
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.nhentai.NhentaiApi
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.destinations.JmDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.JmListScreenDestination
import com.hippo.ehviewer.ui.destinations.SearchPageScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.screen.jm.JmDetailArgs
import com.hippo.ehviewer.ui.screen.research.SearchFilterOptions
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.tarsin.navigate

private data class PendingHistoryDelete(val query: String, val index: Int)

/**
 * 搜索页（照 PicaComic 的结构）：搜索框 → 目标（全部源 + 六源 3×2）→ 该源常用筛选/可折叠高级筛选
 * → 最近搜索 → 右下角提交。
 *
 * 各源能提供哪些排序/语言/分类，统一从 [SearchFilterOptions] 取，页面里不另抄一份
 * （渔夫 12-13 补的能力表就是这一份的唯一来源）。
 *
 * 本次进页期间每个目标的筛选独立保存在 [SearchPageFormState]；切走再切回不丢，切去「全部源」
 * 不带任何筛选。搜索历史区的单删先只在界面移除，5 秒撤销期结束后才落库（离开页面则立即落库），
 * 从而不需要改数据层就能做到「撤销恢复到原位」。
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
    val context = LocalContext.current
    val dao = searchDatabase.searchDao()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val snackbarHostState = LocalSnackBarHostState.current
    val historyDbMutex = remember { Mutex() }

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
    var form by remember {
        mutableStateOf(
            initialSearchPageFormState(
                initialTargetSiteKey = remembered.targetSiteKey,
                initialFilters = SearchFilterValues(
                    sort = remembered.sort,
                    language = remembered.language,
                    categories = remembered.categories,
                    minStars = remembered.minStars,
                    pagesFrom = remembered.pagesFrom,
                    pagesTo = remembered.pagesTo,
                    includeDeleted = remembered.includeDeleted,
                ),
            ),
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
    var history by remember { mutableStateOf(emptyList<String>()) }
    var expandedHistory by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingHistoryDelete?>(null) }
    var pendingDeleteJob by remember { mutableStateOf<Job?>(null) }

    val target = SearchTarget.fromSiteKey(form.targetSiteKey)
    val siteKey = target.siteKey
    val filters = form.currentFilters
    val sorts = remember(siteKey) { siteKey?.let { SearchFilterOptions.sortOf(it) } ?: emptyList() }
    val languages = remember(siteKey) { siteKey?.let { SearchFilterOptions.languagesOf(it) } ?: emptyList() }
    val advancedCount = advancedFilterCount(siteKey, filters)

    suspend fun reloadHistory() {
        history = withContext(Dispatchers.IO) { runCatching { dao.loadSearchHistory() }.getOrDefault(emptyList()) }
    }

    suspend fun <T> writeHistory(block: suspend () -> T): Result<T> = withContext(Dispatchers.IO) {
        historyDbMutex.withLock {
            try {
                Result.success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    fun commitPendingDeletion(pending: PendingHistoryDelete, restoreOnFailure: Boolean) {
        CoroutineScope(Dispatchers.IO).launch {
            val result = historyDbMutex.withLock {
                try {
                    dao.deleteQuery(pending.query)
                    Result.success(Unit)
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            if (result.isFailure && restoreOnFailure) {
                scope.launch {
                    if (pendingDelete == null) {
                        history = restoreSearchHistoryAt(history, pending.index, pending.query)
                    }
                    snackbarHostState.showSnackbar(context.getString(R.string.search_history_delete_failed))
                }
            }
        }
    }

    fun takePendingDeleteForCommit(): String? {
        val query = pendingDelete?.query
        pendingDeleteJob?.cancel()
        pendingDeleteJob = null
        pendingDelete = null
        return query
    }

    /** 结束当前撤销窗口：commit=true 落库删除，false 保留界面现状（由撤销分支负责插回）。 */
    fun finishPendingDelete(commit: Boolean) {
        val pending = pendingDelete
        pendingDeleteJob?.cancel()
        pendingDeleteJob = null
        pendingDelete = null
        if (commit && pending != null) {
            commitPendingDeletion(pending, restoreOnFailure = true)
        }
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

    // 离开搜索页（返回键/手势/返回栈被顶掉）时，还在 5 秒撤销窗口里的单删仍要落库。
    // 用独立的 IO 协程，避免 composition scope 先被取消；同一 Mutex 保证与其它历史写串行。
    DisposableEffect(Unit) {
        onDispose {
            val pending = pendingDelete
            pendingDeleteJob?.cancel()
            pendingDeleteJob = null
            pendingDelete = null
            if (pending != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    historyDbMutex.withLock {
                        runCatching { dao.deleteQuery(pending.query) }
                    }
                }
            }
        }
    }

    fun chooseTarget(newTarget: SearchTarget) {
        if (newTarget == target) return
        form = form.selectTarget(newTarget.siteKey)
        advancedExpanded = false
    }

    fun fillHistoryToEdit(text: String) {
        queryValue = TextFieldValue(text, TextRange(text.length))
        focusRequester.requestFocus()
    }

    fun deleteHistoryAt(index: Int) {
        val item = history.getOrNull(index) ?: return
        // 同一时刻只保留一个可撤销的删除；上一个立即落库，避免连续删时丢删除。
        finishPendingDelete(commit = true)
        history = removeSearchHistoryAt(history, index)
        val pending = PendingHistoryDelete(item, index)
        pendingDelete = pending
        pendingDeleteJob = scope.launch {
            val result = withTimeoutOrNull(5000L) {
                snackbarHostState.showSnackbar(
                    message = context.getString(R.string.search_history_deleted, item),
                    actionLabel = context.getString(R.string.search_history_undo),
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (pendingDelete != pending) return@launch
            pendingDelete = null
            pendingDeleteJob = null
            if (result == SnackbarResult.ActionPerformed) {
                history = restoreSearchHistoryAt(history, pending.index, pending.query)
            } else {
                commitPendingDeletion(pending, restoreOnFailure = true)
            }
        }
    }

    fun confirmClearHistory() {
        showClearHistoryDialog = false
        pendingDeleteJob?.cancel()
        pendingDeleteJob = null
        pendingDelete = null
        history = emptyList()
        expandedHistory = false
        scope.launch {
            val result = writeHistory { dao.clear() }
            if (result.isSuccess) {
                snackbarHostState.showSnackbar(context.getString(R.string.search_history_cleared_message))
            } else {
                reloadHistory()
                snackbarHostState.showSnackbar(context.getString(R.string.search_history_clear_failed))
            }
        }
    }

    fun submit(text: String = queryValue.text) {
        val q = text.trim()
        if (q.isEmpty() || submitting) return
        if (editingResult && isUnchangedEditedQuery(initialQuery, q)) {
            // 关键词没变：直接回原结果页，不发请求、不动旧结果的来源/筛选/滚动位置；
            // 若还有待落库的单删，先落库再退。
            takePendingDeleteForCommit()?.let { pendingQuery ->
                CoroutineScope(Dispatchers.IO).launch {
                    historyDbMutex.withLock {
                        runCatching { dao.deleteQuery(pendingQuery) }
                    }
                }
            }
            navigator.popBackStack()
            return
        }
        val effective = effectiveSearchFilters(siteKey, form.currentFilters)
        val route = resolveSearchSubmit(q, siteKey, effective.sort) ?: return
        val state = SearchPageMemoryState(
            query = q,
            targetSiteKey = siteKey,
            sort = effective.sort,
            language = effective.language,
            categories = effective.categories,
            minStars = effective.minStars,
            pagesFrom = effective.pagesFrom,
            pagesTo = effective.pagesTo,
            includeDeleted = effective.includeDeleted,
        )
        val pendingQuery = takePendingDeleteForCommit()
        queryValue = TextFieldValue(q, TextRange(q.length))
        focusManager.clearFocus()
        submitting = true
        scope.launch {
            try {
                writeHistory {
                    if (pendingQuery != null) dao.deleteQuery(pendingQuery)
                    dao.deleteQuery(q)
                    dao.insert(Search(System.currentTimeMillis(), q))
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
                            if (editJmOnly && siteKey == SiteKey.JM) {
                                navigator.navigate(
                                    SourceResearchScreenDestination(
                                        source = originKey,
                                        query = route.query,
                                        jmOnly = true,
                                        sort = effective.sort,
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
                                source = siteKey.orEmpty(),
                                query = route.query,
                                only = true,
                                sort = effective.sort,
                                categories = effective.categories.joinToString(","),
                                language = effective.language,
                                minStars = effective.minStars,
                                pagesFrom = effective.pagesFrom.toIntOrNull() ?: 0,
                                pagesTo = effective.pagesTo.toIntOrNull() ?: 0,
                                includeDeleted = effective.includeDeleted,
                            ),
                        ) {
                            popUpTo(SourceResearchScreenDestination) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                } else {
                    // 普通搜索页退出返回栈：一次导航事务把搜索页从栈里移除并进入目标页，
                    // 不在写库协程里先 pop 再 navigate（两步之间会闪旧页，也可能被返回键打断）；
                    // 下次点搜索栏时由 SearchPageMemory 回填这份搜索状态。
                    when (route) {
                        is SearchSubmitRoute.JmDetail -> navigator.navigate(
                            JmDetailScreenDestination(JmDetailArgs(route.albumId)),
                        ) {
                            popUpTo(SearchPageScreenDestination) { inclusive = true }
                        }
                        is SearchSubmitRoute.AllSources -> navigator.navigate(
                            SourceResearchScreenDestination(
                                source = Sites.keyOf(Settings.contentSource.value),
                                query = route.query,
                            ),
                        ) {
                            popUpTo(SearchPageScreenDestination) { inclusive = true }
                        }
                        is SearchSubmitRoute.JmList -> {
                            // 禁漫不在 ResearchSource 枚举里（那个枚举在 core，动它会牵 iOS），
                            // 单源关键词搜索直接进它自己的列表页，查询词和排序都带过去。
                            navigator.navigate(
                                JmListScreenDestination(query = route.query, order = route.order),
                            ) {
                                popUpTo(SearchPageScreenDestination) { inclusive = true }
                            }
                        }
                        is SearchSubmitRoute.SingleSource -> {
                            navigator.navigate(
                                SourceResearchScreenDestination(
                                    source = siteKey.orEmpty(),
                                    query = route.query,
                                    only = true,
                                    sort = effective.sort,
                                    categories = effective.categories.joinToString(","),
                                    language = effective.language,
                                    minStars = effective.minStars,
                                    pagesFrom = effective.pagesFrom.toIntOrNull() ?: 0,
                                    pagesTo = effective.pagesTo.toIntOrNull() ?: 0,
                                    includeDeleted = effective.includeDeleted,
                                ),
                            ) {
                                popUpTo(SearchPageScreenDestination) { inclusive = true }
                            }
                        }
                    }
                }
            } finally {
                submitting = false
            }
        }
    }

    val clearHistoryLabel = stringResource(R.string.search_clear)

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
                Icon(imageVector = Icons.Default.Search, contentDescription = stringResource(R.string.search_go))
            }
        },
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.padding(contentPadding).fillMaxSize(),
            // 底部给浮动的提交按钮让位：不留这一档，最后一屏的 chip 会压在按钮下面
            contentPadding = PaddingValues(bottom = 132.dp),
        ) {
            item(key = "target") {
                SectionTitle(stringResource(R.string.search_target))
                TargetChips(target = target) { chooseTarget(it) }
            }
            if (siteKey == null) {
                item(key = "target-hint") {
                    Text(
                        text = stringResource(R.string.search_target_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            } else {
                if (sorts.isNotEmpty()) {
                    item(key = "sort") {
                        FilterSectionHeader(
                            title = stringResource(R.string.search_sort),
                            active = filters.sort.isNotBlank(),
                            onReset = { form = form.resetCurrentFilters() },
                        )
                        OptionChipRow(
                            options = sorts,
                            selected = { filters.sort == it },
                            onSelect = { value ->
                                form = form.updateCurrentFilters {
                                    it.copy(sort = if (it.sort == value) "" else value)
                                }
                            },
                            labelFor = { value, fallback -> sortOptionLabel(value, fallback) },
                        )
                    }
                }
                if (languages.isNotEmpty()) {
                    item(key = "language") {
                        FilterSectionHeader(
                            title = stringResource(R.string.search_language),
                            active = filters.language.isNotBlank(),
                            onReset = { form = form.resetCurrentFilters() },
                        )
                        OptionChipRow(
                            options = languages,
                            selected = { filters.language == it },
                            onSelect = { value ->
                                form = form.updateCurrentFilters {
                                    it.copy(language = if (it.language == value) "" else value)
                                }
                            },
                            labelFor = { value, fallback -> languageOptionLabel(value, fallback) },
                        )
                    }
                }
                if (supportsAdvancedFilters(siteKey)) {
                    item(key = "advanced-header") {
                        AdvancedFilterHeader(
                            expanded = advancedExpanded,
                            count = advancedCount,
                            active = advancedCount > 0,
                            onToggle = { advancedExpanded = !advancedExpanded },
                            onReset = { form = form.resetCurrentFilters() },
                        )
                    }
                    if (advancedExpanded) {
                        item(key = "advanced-categories") {
                            FilterHint(stringResource(R.string.search_categories))
                            OptionChipRow(
                                options = SearchFilterOptions.ehCategories.map { it.first to it.second },
                                selected = { it in filters.categories },
                                onSelect = { key ->
                                    form = form.updateCurrentFilters {
                                        it.copy(
                                            categories = if (key in it.categories) {
                                                it.categories - key
                                            } else {
                                                it.categories + key
                                            },
                                        )
                                    }
                                },
                                labelFor = { _, fallback -> fallback },
                            )
                        }
                        item(key = "advanced-stars") {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                item(key = "stars-label") {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = stringResource(R.string.search_min_stars),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                }
                                items((1..5).toList(), key = { "star-$it" }) { star ->
                                    ChoiceChip(
                                        label = star.toString(),
                                        selected = filters.minStars == star,
                                        onClick = {
                                            form = form.updateCurrentFilters {
                                                it.copy(minStars = if (it.minStars == star) 0 else star)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        item(key = "advanced-pages") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.search_pages),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(Modifier.width(12.dp))
                                NumberBox(
                                    value = filters.pagesFrom,
                                    onChange = { value ->
                                        form = form.updateCurrentFilters { it.copy(pagesFrom = value) }
                                    },
                                    hint = stringResource(R.string.search_pages_from),
                                    modifier = Modifier.width(92.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                NumberBox(
                                    value = filters.pagesTo,
                                    onChange = { value ->
                                        form = form.updateCurrentFilters { it.copy(pagesTo = value) }
                                    },
                                    hint = stringResource(R.string.search_pages_to),
                                    modifier = Modifier.width(92.dp),
                                )
                            }
                        }
                        item(key = "advanced-deleted") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ChoiceChip(
                                    label = stringResource(R.string.search_include_deleted),
                                    selected = filters.includeDeleted,
                                    onClick = {
                                        form = form.updateCurrentFilters {
                                            it.copy(includeDeleted = !it.includeDeleted)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (history.isNotEmpty()) {
                item(key = "history-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 18.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.search_recent_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                finishPendingDelete(commit = true)
                                showClearHistoryDialog = true
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(text = clearHistoryLabel)
                        }
                    }
                }
                val shownHistory = visibleSearchHistory(history, expandedHistory)
                itemsIndexed(shownHistory, key = { _, item -> item }) { index, item ->
                    HistoryRow(
                        text = item,
                        onClick = { submit(item) },
                        onEdit = { fillHistoryToEdit(item) },
                        onDelete = { deleteHistoryAt(index) },
                    )
                }
                if (history.size > SEARCH_HISTORY_PREVIEW) {
                    item(key = "history-toggle") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { expandedHistory = !expandedHistory },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (expandedHistory) {
                                    stringResource(R.string.search_history_collapse)
                                } else {
                                    stringResource(R.string.search_history_expand, history.size)
                                },
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        ClearSearchHistoryDialog(
            count = searchHistoryClearCount(history),
            onDismiss = { showClearHistoryDialog = false },
            onConfirm = { confirmClearHistory() },
        )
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.search_back))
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
        if (query.text.isNotEmpty()) {
            IconButton(
                onClick = {
                    onQueryChange(TextFieldValue(""))
                    focusManager.clearFocus()
                    keyboardController?.hide()
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.search_clear_input))
            }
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

@Composable
private fun FilterSectionHeader(
    title: String,
    active: Boolean,
    onReset: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            ResetFilterButton(onReset)
        }
    }
}

@Composable
private fun ResetFilterButton(onReset: () -> Unit) {
    TextButton(
        onClick = onReset,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Text(text = stringResource(R.string.search_reset))
    }
}

@Composable
private fun AdvancedFilterHeader(
    expanded: Boolean,
    count: Int,
    active: Boolean,
    onToggle: () -> Unit,
    onReset: () -> Unit,
) {
    val title = if (!expanded && count > 0) {
        stringResource(R.string.search_advanced_with_count, count)
    } else {
        stringResource(R.string.search_advanced)
    }
    val action = stringResource(if (expanded) R.string.search_collapse else R.string.search_expand)
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = action) { onToggle() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (active) {
            ResetFilterButton(onReset)
        }
        TextButton(
            onClick = onToggle,
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Text(text = action)
        }
    }
}

@Composable
private fun FilterHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
    )
}

@Composable
private fun OptionChipRow(
    options: List<Pair<String, String>>,
    selected: (String) -> Boolean,
    onSelect: (String) -> Unit,
    labelFor: @Composable (value: String, fallback: String) -> String,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = { it.second }) { option ->
            ChoiceChip(
                label = labelFor(option.second, option.first),
                selected = selected(option.second),
            ) { onSelect(option.second) }
        }
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    visualHeight: Dp = 40.dp,
    fillWidth: Boolean = false,
    alignStart: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .height(visualHeight)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (alignStart) Arrangement.Start else Arrangement.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = fg,
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = fg,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NumberBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = { text -> onChange(text.filter { it.isDigit() }.take(4)) },
            modifier = Modifier.fillMaxSize(),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun TargetChips(target: SearchTarget, onSelect: (SearchTarget) -> Unit) {
    val sources = remember { SearchTarget.entries.filter { it != SearchTarget.ALL } }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        ChoiceChip(
            label = stringResource(SearchTarget.ALL.labelRes),
            selected = target == SearchTarget.ALL,
            modifier = Modifier.fillMaxWidth(),
            visualHeight = 44.dp,
            fillWidth = true,
            alignStart = true,
            onClick = { onSelect(SearchTarget.ALL) },
        )
        Spacer(Modifier.height(4.dp))
        sources.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { item ->
                    ChoiceChip(
                        label = stringResource(item.labelRes),
                        selected = target == item,
                        modifier = Modifier.weight(1f),
                        fillWidth = true,
                        onClick = { onSelect(item) },
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    text: String,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 16.dp, end = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = text,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onEdit) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = stringResource(R.string.search_history_fill_edit),
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.search_history_delete),
            )
        }
    }
}

@Composable
private fun sortOptionLabel(value: String, fallback: String): String {
    val res = when (value) {
        NhentaiApi.SORT_DATE -> R.string.search_sort_date
        NhentaiApi.SORT_POPULAR_TODAY -> R.string.search_sort_popular_today
        NhentaiApi.SORT_POPULAR_WEEK -> R.string.search_sort_popular_week
        NhentaiApi.SORT_POPULAR_MONTH -> R.string.search_sort_popular_month
        NhentaiApi.SORT_POPULAR -> R.string.search_sort_popular_all
        JmApi.ORDER_LATEST -> R.string.search_sort_latest
        JmApi.ORDER_TOTAL_RANKING -> R.string.search_sort_total_ranking
        JmApi.ORDER_MONTH_RANKING -> R.string.search_sort_month_ranking
        JmApi.ORDER_WEEK_RANKING -> R.string.search_sort_week_ranking
        JmApi.ORDER_DAY_RANKING -> R.string.search_sort_day_ranking
        JmApi.ORDER_MAX_PICTURES -> R.string.search_sort_max_pictures
        JmApi.ORDER_MAX_LIKES -> R.string.search_sort_max_likes
        "dd" -> R.string.search_sort_newest
        "da" -> R.string.search_sort_oldest
        "ld" -> R.string.search_sort_most_liked
        "vd" -> R.string.search_sort_most_named
        else -> return fallback
    }
    return stringResource(res)
}

@Composable
private fun languageOptionLabel(value: String, fallback: String): String {
    val res = when (value) {
        "all" -> R.string.search_language_all
        "chinese" -> R.string.search_language_chinese
        "english" -> R.string.search_language_english
        "japanese" -> R.string.search_language_japanese
        "korean" -> R.string.search_language_korean
        "spanish" -> R.string.search_language_spanish
        "french" -> R.string.search_language_french
        "german" -> R.string.search_language_german
        "russian" -> R.string.search_language_russian
        "portuguese" -> R.string.search_language_portuguese
        "thai" -> R.string.search_language_thai
        "vietnamese" -> R.string.search_language_vietnamese
        "italian" -> R.string.search_language_italian
        "polish" -> R.string.search_language_polish
        "dutch" -> R.string.search_language_dutch
        else -> return fallback
    }
    return stringResource(res)
}

/** 目标：全部源 + 六个站。单源搜索走结果页的 only 模式，只拉这一家。 */
private enum class SearchTarget(@StringRes val labelRes: Int, val siteKey: String?) {
    ALL(R.string.search_target_all, null),
    EH(R.string.search_source_eh, SiteKey.EH),
    NHENTAI(R.string.search_source_nhentai, SiteKey.NHENTAI),
    HITOMI(R.string.search_source_hitomi, SiteKey.HITOMI),
    HTMANGA(R.string.search_source_htmanga, SiteKey.HTMANGA),
    PICACG(R.string.search_source_picacg, SiteKey.PICACG),
    JM(R.string.search_source_jm, SiteKey.JM),
    ;

    companion object {
        /** 列表页带进来的 SiteKey → 目标；认不出来退回「全部源」。 */
        fun fromSiteKey(siteKey: String?): SearchTarget = entries.firstOrNull { it.siteKey != null && it.siteKey == siteKey } ?: ALL
    }
}
