package com.hippo.ehviewer.ui.screen

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ehviewer.core.database.model.Search
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.EhApplication.Companion.searchDatabase
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.screen.research.openUnifiedSearch
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 搜索页（照 PicaComic 的结构）：搜索框 → 目标（选源）→ 该源的排序 → 历史搜索 → 右下角提交。
 *
 * 与旧的「搜索条下拉建议」的区别：旧的是边打边看建议，搜哪个源全靠默认；
 * 这里把「搜哪个源、按什么排序」放在手边，历史搜索点一下直接搜。
 *
 * 现在只有「禁漫」的排序真接了接口（`JmApi.orders`）；其余源的排序在渔夫把
 * `SearchFilter` 交过来之后逐源接上，没接的源**不显示排序行**，不给假按钮。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.SearchPageScreen(
    navigator: DestinationsNavigator,
    initialQuery: String = "",
) = Screen(navigator) {
    // 导航必须在主线程：写库那步自己 withContext(IO)，别让整个 scope 跑在 IO 上
    val scope = rememberCoroutineScope()
    val dao = searchDatabase.searchDao()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    var query by remember { mutableStateOf(initialQuery) }
    var target by remember { mutableStateOf(SearchTarget.ALL) }
    var jmOrder by remember { mutableStateOf(JmOrder.LATEST) }
    var history by remember { mutableStateOf(emptyList<String>()) }
    var expandedHistory by remember { mutableStateOf(false) }

    suspend fun reloadHistory() {
        history = withContext(Dispatchers.IO) { runCatching { dao.list(60) }.getOrDefault(emptyList()) }
    }

    LaunchedEffect(Unit) {
        reloadHistory()
        if (initialQuery.isBlank()) runCatching { focusRequester.requestFocus() }
    }

    fun submit(text: String = query) {
        val q = text.trim()
        if (q.isEmpty()) return
        query = q
        focusManager.clearFocus()
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    dao.deleteQuery(q)
                    dao.insert(Search(System.currentTimeMillis(), q))
                }
            }
            reloadHistory()
            val site = target.siteKey
            if (site == null) {
                navigator.openUnifiedSearch(Sites.keyOf(Settings.contentSource.value), q)
            } else {
                navigator.navigate(
                    SourceResearchScreenDestination(
                        source = site,
                        query = q,
                        only = true,
                        order = if (site == SiteKey.JM) jmOrder.value else "",
                    ),
                )
            }
        }
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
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
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item {
                SectionTitle("目标")
                TargetChips(target = target) { target = it }
            }
            val sorts = target.sorts
            if (sorts.isNotEmpty()) {
                item {
                    SectionTitle("排序")
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sorts.forEach { order ->
                            Chip(
                                label = order.label,
                                selected = jmOrder == order,
                                onClick = { jmOrder = order },
                                modifier = Modifier.weight(1f),
                            )
                        }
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
    query: String,
    onQueryChange: (String) -> Unit,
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
            if (query.isEmpty()) {
                Text(
                    text = "搜索 / 链接 / ID",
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
                        onClick = { onSelect(item) },
                        modifier = Modifier.weight(1f),
                    )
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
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

    /** 目前只有禁漫的排序真接进请求，其余源返回空——宁可不显示，也别给点了没反应的按钮。 */
    val sorts: List<JmOrder> get() = if (this == JM) JmOrder.entries else emptyList()
}

private enum class JmOrder(val label: String, val value: String) {
    LATEST("最新", "mr"),
    HOT("热门", "mv"),
    WEEK("周榜", "mv_w"),
    MONTH("月榜", "mv_m"),
}
