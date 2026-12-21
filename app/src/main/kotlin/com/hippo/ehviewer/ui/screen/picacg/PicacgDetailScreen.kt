package com.hippo.ehviewer.ui.screen.picacg

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceChapter
import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceGalleryDetail
import com.ehviewer.core.util.launchUI
import com.hippo.ehviewer.picacg.PicacgChapterDownload
import com.hippo.ehviewer.picacg.PicacgChapterRequest
import com.hippo.ehviewer.picacg.PicacgHistory
import com.hippo.ehviewer.picacg.PicacgRepository
import com.hippo.ehviewer.picacg.continuePoint
import com.hippo.ehviewer.picacg.picacgGalleryEntity
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.PageErrorNotice
import com.hippo.ehviewer.ui.common.errorLoginHandler
import com.hippo.ehviewer.ui.common.finishedDownloadsHandler
import com.hippo.ehviewer.ui.common.switchSourceHandler
import com.hippo.ehviewer.ui.destinations.PicacgDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.ReaderScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.reader.ReaderScreenArgs
import com.hippo.ehviewer.ui.screen.detail.DetailActionBar
import com.hippo.ehviewer.ui.screen.detail.DetailAuthor
import com.hippo.ehviewer.ui.screen.detail.DetailAuthorRow
import com.hippo.ehviewer.ui.screen.detail.DetailDownloadUi
import com.hippo.ehviewer.ui.screen.detail.DetailInfoHeader
import com.hippo.ehviewer.ui.screen.detail.DetailStyle
import com.hippo.ehviewer.ui.screen.detail.DetailTagChip
import com.hippo.ehviewer.ui.screen.detail.DetailTopBar
import com.hippo.ehviewer.ui.screen.detail.DetailTopBarMoreMenu
import com.hippo.ehviewer.ui.screen.detail.abbreviateDetailId
import com.hippo.ehviewer.ui.screen.detail.detailTagSearchQuery
import com.hippo.ehviewer.ui.screen.detail.rememberStandardDetailMenuItems
import com.hippo.ehviewer.ui.startDownload
import com.hippo.ehviewer.ui.tools.readerEntryPage
import com.hippo.ehviewer.ui.tools.rememberProgressEntry
import com.hippo.ehviewer.ui.tools.resumeLabel
import com.hippo.ehviewer.util.AppHelper
import com.hippo.ehviewer.util.addTextToClipboard
import com.hippo.ehviewer.util.findActivity
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 哔咔详情页：封面 / 标题 / 作者 / 页数 / 标签 / 简介 + **章节列表**。
 *
 * 哔咔是一本书多话，所以「阅读」不是一步直达：先选话，或者点「开始阅读」从第一话继续。
 * 进度按 (本子 id, 话) 存在 [PicacgHistory] 里，每一话各自记得自己读到哪。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.PicacgDetailScreen(
    navigator: DestinationsNavigator,
    id: String,
    vm: PicacgDetailViewModel = viewModel { PicacgDetailViewModel(id) },
) = Screen(navigator) {
    DrawerHandle(true)

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var tip by remember { mutableStateOf<String?>(null) }
    // 点「已下载 N 页」先确认，别一键就把图删了
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var favMenuOpen by remember { mutableStateOf(false) }
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(tip) {
        tip?.let {
            snackbarHostState.showSnackbar(it)
            tip = null
        }
    }

    LaunchedEffect(Unit) {
        PicacgHistory.load()
        vm.ensureLoaded()
    }

    LaunchedEffect(vm.detail) {
        if (vm.detail != null) vm.refreshFavoriteState()
    }

    LaunchedEffect(vm.favMessage) {
        vm.favMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.favMessage = null
        }
    }

    // 下载是后台任务：入队后立刻返回，页表也是一话下完才写清单。
    // 刷一次基本刷不到，所以隔一会儿刷几次（假数据几秒下完；真站慢时也能看到「已下载 x/y 页」）。
    fun watchChapterDownloads() {
        scope.launch {
            repeat(6) {
                delay(1500)
                vm.refreshChapterDownloads()
            }
        }
    }

    fun copyText(text: String, message: String) {
        with(context) { addTextToClipboard(text) }
        scope.launch { snackbarHostState.showSnackbar(message) }
    }
    val menuDetail = vm.detail
    val fullId = menuDetail?.gallery?.id.orEmpty()
    val displayId = abbreviateDetailId(fullId)
    val menuItems = rememberStandardDetailMenuItems(
        title = menuDetail?.gallery?.title.orEmpty(),
        copyId = fullId.takeIf { it.isNotBlank() },
        // 哔咔只有 API 域名、没有可靠的作品网页模板：不提供复制链接，分享只带标题。
        link = null,
        displayId = displayId,
        onCopy = { text, message -> copyText(text, message) },
        onShare = { text -> with(context) { AppHelper.share(findActivity(), text) } },
        onSearchByTitle = { query ->
            navigator.navigate(SourceResearchScreenDestination(source = SiteKey.PICACG, query = query))
        },
    )

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            DetailTopBar(
                title = stringResource(R.string.detail_title),
                onBack = { navigator.popBackStack() },
                actions = {
                    if (vm.detail != null) {
                        DetailTopBarMoreMenu(
                            expanded = menuExpanded,
                            onExpandedChange = { menuExpanded = it },
                            items = menuItems,
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        val detail = vm.detail
        val error = vm.error
        Box(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
            when {
                detail == null && vm.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                detail == null && error != null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    val switchTitle = detail?.gallery?.title.orEmpty()
                    PageErrorNotice(
                        raw = error.message,
                        rateLimited = error.rateLimited,
                        retryAfterSeconds = error.retryAfterSeconds,
                        rateLimitKey = error,
                        onRetry = { vm.load() },
                        onBack = { navigator.popBackStack() },
                        hasSwitchSourceQuery = switchTitle.isNotBlank(),
                        onLogin = errorLoginHandler(navigator, SiteKey.PICACG),
                        onSwitchSource = switchSourceHandler(navigator, SiteKey.PICACG, switchTitle),
                        onViewDownloads = finishedDownloadsHandler(navigator),
                        modifier = Modifier.padding(24.dp),
                    )
                }
                detail != null -> {
                    val copiedIdMessage = stringResource(R.string.detail_copied_id, abbreviateDetailId(detail.gallery.id))
                    val copiedTagMessage = stringResource(R.string.copied_to_clipboard)
                    PicacgDetailContent(
                        detail = detail,
                        related = vm.related,
                        progressOf = { chapter -> PicacgHistory.progressOf(detail.gallery.id, chapter) },
                        latestChapter = PicacgHistory.latestChapter(detail.gallery.id),
                        favorite = vm.localFavorited || vm.networkFavorited == true,
                        onTitleLongClick = { menuExpanded = true },
                        onCopyId = { copyText(detail.gallery.id, copiedIdMessage) },
                        onCopyTag = { name -> copyText(name, copiedTagMessage) },
                        onTagClick = { name ->
                            val search = detailTagSearchQuery(SiteKey.PICACG, null, name)
                            if (search.query.isNotBlank()) {
                                navigator.navigate(
                                    SourceResearchScreenDestination(
                                        source = SiteKey.PICACG,
                                        query = search.query,
                                        displayQuery = search.displayQuery,
                                    ),
                                )
                            }
                        },
                        onFavorite = { favMenuOpen = true },
                        onRead = { chapter, page ->
                            navigator.navigate(
                                ReaderScreenDestination(ReaderScreenArgs.Picacg(detail.gallery.id, chapter, page)),
                            )
                        },
                        onOpenRelated = { relatedId ->
                            navigator.navigate(PicacgDetailScreenDestination(relatedId))
                        },
                        onDownload = {
                            // 整本下载要把之前的「只下某一话」撤掉，否则会接着上一话
                            PicacgChapterRequest.clear(detail.gallery.id)
                            val entity = runCatching { picacgGalleryEntity(detail) }
                            entity.fold(
                                onSuccess = {
                                    launchUI {
                                        startDownload(false, it)
                                        watchChapterDownloads()
                                    }
                                },
                                onFailure = { tip = it.message ?: "这本暂时不能下载" },
                            )
                        },
                        chapterDownloads = vm.chapterDownloads,
                        onDownloadChapter = { chapter ->
                            // runner 不收章节参数，取页器在 plan() 里读这个一次性选择
                            PicacgChapterRequest.set(detail.gallery.id, chapter)
                            val entity = runCatching { picacgGalleryEntity(detail) }
                            entity.fold(
                                onSuccess = {
                                    launchUI {
                                        startDownload(false, it)
                                        watchChapterDownloads()
                                    }
                                },
                                onFailure = { tip = it.message ?: "这本暂时不能下载" },
                            )
                        },
                        onDeleteChapter = { chapter -> deleteTarget = chapter },
                    )
                }
            }
            // 收藏菜单：本地 / 网络两条轴，和 E 站一致；哔咔没有夹子，网络侧就是一个开关
            if (favMenuOpen) {
                val signedIn = PicacgRepository.signedIn()
                AlertDialog(
                    onDismissRequest = { favMenuOpen = false },
                    title = { Text(text = "收藏") },
                    text = {
                        Column {
                            Text(
                                text = if (vm.localFavorited) "本地收藏 ✓" else "本地收藏",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !vm.favBusy) {
                                        scope.launch { vm.toggleLocalFavorite() }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 14.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            HorizontalDivider()
                            val networkLabel = when {
                                !signedIn -> "网络收藏（需登录）"
                                vm.networkFavorited == true -> "移出网络收藏 ✓"
                                else -> "加入网络收藏"
                            }
                            Text(
                                text = networkLabel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = signedIn && !vm.favBusy) {
                                        scope.launch { vm.toggleNetworkFavorite() }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 14.dp),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (signedIn) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            if (!signedIn) {
                                Text(
                                    text = "哔咔网络收藏需要登录，当前只切换本地收藏",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { favMenuOpen = false }) { Text(text = "关闭") } },
                )
            }

            // 删除确认放在 when 外面：when 是 -> 表达式形式，分支里跟不了第二条语句
            deleteTarget?.let { chapter ->
                val chapterTitle = vm.detail?.chapters?.firstOrNull { it.id == chapter }?.title ?: "第 $chapter 话"
                AlertDialog(
                    onDismissRequest = { deleteTarget = null },
                    title = { Text(text = "删除这一话？") },
                    text = { Text(text = "$chapterTitle 下载的图片会从本地删掉，站点上的收藏不受影响。") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                deleteTarget = null
                                scope.launch {
                                    val left = vm.deleteChapter(chapter)
                                    tip = if (left == 0) "已删除，整本下载记录也撤掉了" else "已删除这一话"
                                }
                            },
                        ) { Text(text = "删除") }
                    },
                    dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(text = "取消") } },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PicacgDetailContent(
    detail: SourceGalleryDetail,
    related: List<SourceGallery>,
    progressOf: (String) -> Int,
    latestChapter: String?,
    favorite: Boolean,
    onTitleLongClick: () -> Unit,
    onCopyId: () -> Unit,
    onCopyTag: (String) -> Unit,
    onTagClick: (String) -> Unit,
    onFavorite: () -> Unit,
    onRead: (chapter: String, page: Int) -> Unit,
    onOpenRelated: (String) -> Unit,
    onDownload: () -> Unit,
    chapterDownloads: Map<String, PicacgChapterDownload>,
    onDownloadChapter: (chapter: String) -> Unit,
    onDeleteChapter: (chapter: String) -> Unit,
) {
    val gallery = detail.gallery
    val chapters = detail.chapters
    val firstChapter = chapters.firstOrNull()
    // 主按钮按「最近读过的那一话」续读，不再固定回第一话
    val resume = continuePoint(
        chapterIds = chapters.map { it.id },
        latestChapter = latestChapter,
        progressOf = progressOf,
    )
    // 统一进度表优先（多话本：chapter 决定回哪一话）；读不到退回哔咔自己的 history
    val unified = rememberProgressEntry(SiteKey.PICACG, gallery.id)
    val unifiedChapter = unified?.chapter?.takeIf { c ->
        c.isNotBlank() && chapters.any { it.id == c }
    }
    val unifiedPage = unified?.page
    val unifiedLabel = if (unified != null) resumeLabel(unified.page, unified.total) else null
    val readLabel = unifiedLabel ?: when {
        resume == null -> stringResource(R.string.progress_start)
        resume.resumable -> "续读 第 ${resume.chapterNumber} 话 · 第 ${resume.page + 1} 页"
        else -> stringResource(R.string.progress_start)
    }
    val unitPages = stringResource(R.string.unit_pages)
    val unitChapters = stringResource(R.string.unit_chapters)
    val authorLabel = stringResource(R.string.detail_author)
    val meta = buildList {
        add(stringResource(R.string.search_source_picacg))
        if (gallery.pageCount > 0) add("${gallery.pageCount} $unitPages")
        if (chapters.isNotEmpty()) add("${chapters.size} $unitChapters")
    }.joinToString(" · ")
    val authors = detail.artists.filter { it.isNotBlank() }.ifEmpty {
        listOfNotNull(gallery.subtitle?.takeIf { it.isNotBlank() })
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            DetailInfoHeader(
                modifier = Modifier.padding(horizontal = DetailStyle.horizontal, vertical = DetailStyle.top),
                cover = {
                    PicacgImage(
                        image = gallery.cover,
                        modifier = Modifier
                            .width(DetailStyle.coverWidth)
                            .aspectRatio(0.72f)
                            .clip(MaterialTheme.shapes.medium),
                    )
                },
                title = gallery.title,
                onTitleLongClick = onTitleLongClick,
                author = {
                    DetailAuthorRow(
                        label = authorLabel,
                        authors = authors.map { DetailAuthor(it) },
                    )
                },
                meta = meta,
                displayId = abbreviateDetailId(gallery.id),
                copyId = gallery.id,
                onCopyId = onCopyId,
                extra = {
                    if (gallery.tags.isNotEmpty()) {
                        FlowRow {
                            gallery.tags.forEach { tag ->
                                DetailTagChip(
                                    text = tag.name,
                                    onClick = { onTagClick(tag.name) },
                                    onCopy = { onCopyTag(tag.name) },
                                )
                            }
                        }
                    }
                },
            )
        }

        item {
            // 整本无下载状态：主按钮固定「下载」可点；收藏进操作行（点开本地/网络两轴弹窗）
            DetailActionBar(
                download = DetailDownloadUi(R.string.download, enabled = true),
                favorite = favorite,
                readLabel = readLabel,
                onDownload = onDownload,
                onFavorite = onFavorite,
                onRead = {
                    when {
                        unified != null && unifiedChapter != null -> onRead(unifiedChapter, readerEntryPage(unifiedPage, unified.total))
                        resume != null -> onRead(resume.chapterId, resume.page)
                        else -> {
                            val chapter = firstChapter?.id ?: "1"
                            onRead(chapter, 0)
                        }
                    }
                },
                modifier = Modifier.padding(horizontal = DetailStyle.horizontal),
            )
            Spacer(Modifier.height(12.dp))
        }

        if (chapters.isNotEmpty()) {
            item {
                Text(
                    text = "章节",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            items(chapters, key = { it.id }) { chapter ->
                ChapterRow(
                    chapter = chapter,
                    progress = progressOf(chapter.id),
                    download = chapterDownloads[chapter.id],
                    onRead = { onRead(chapter.id, progressOf(chapter.id)) },
                    onDownload = { onDownloadChapter(chapter.id) },
                    onDelete = { onDeleteChapter(chapter.id) },
                )
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Text(
                text = "相关推荐",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        item {
            if (related.isEmpty()) {
                Text(
                    text = "暂无相关推荐",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(related, key = { it.id }) { gallery ->
                        RelatedCard(gallery) { onOpenRelated(gallery.id) }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** 相关推荐卡片：和 E 站/nhentai 详情页底部那一行长得一样（封面 + 两行标题）。 */
@Composable
private fun RelatedCard(gallery: SourceGallery, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        PicacgImage(
            image = gallery.cover,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(MaterialTheme.shapes.medium),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = gallery.title,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChapterRow(
    chapter: SourceChapter,
    progress: Int,
    download: PicacgChapterDownload?,
    onRead: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRead)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = chapter.title.ifBlank { "第 ${chapter.index + 1} 话" }, style = MaterialTheme.typography.bodyMedium)
            chapter.pageCount?.let {
                Text(
                    text = "$it 页",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            // 三态：整话下完 → 可点删除；下了一半 → 显示进度、点了继续；没下过 → 下载
            val label = when {
                download?.complete == true -> "已下载 ${download.downloaded} 页"
                download != null -> "已下载 ${download.downloaded}/${download.total} 页"
                else -> "下载"
            }
            val done = download?.complete == true
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (done || download == null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = if (done) onDelete else onDownload)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            if (progress > 0) {
                Text(
                    text = "读到 ${progress + 1} 页",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
