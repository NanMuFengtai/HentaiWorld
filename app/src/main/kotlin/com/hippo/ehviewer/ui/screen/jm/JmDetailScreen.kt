package com.hippo.ehviewer.ui.screen.jm

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.favorites.FavoriteMirror
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.jm.JmAuth
import com.hippo.ehviewer.jm.JmDownloader
import com.hippo.ehviewer.jm.JmFavorites
import com.hippo.ehviewer.jm.JmHistory
import com.hippo.ehviewer.jm.JmHistoryEntry
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.ErrorNotice
import com.hippo.ehviewer.ui.common.LocalizedErrorNotice
import com.hippo.ehviewer.ui.destinations.JmCommentsScreenDestination
import com.hippo.ehviewer.ui.destinations.JmListScreenDestination
import com.hippo.ehviewer.ui.destinations.JmLoginScreenDestination
import com.hippo.ehviewer.ui.destinations.ReaderScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.reader.ReaderScreenArgs
import com.hippo.ehviewer.ui.screen.detail.DetailActionBar
import com.hippo.ehviewer.ui.screen.detail.DetailAuthor
import com.hippo.ehviewer.ui.screen.detail.DetailAuthorRow
import com.hippo.ehviewer.ui.screen.detail.DetailContentPadding
import com.hippo.ehviewer.ui.screen.detail.DetailDownloadUi
import com.hippo.ehviewer.ui.screen.detail.DetailInfoHeader
import com.hippo.ehviewer.ui.screen.detail.DetailMenuItem
import com.hippo.ehviewer.ui.screen.detail.DetailMoreMenu
import com.hippo.ehviewer.ui.screen.detail.DetailStyle
import com.hippo.ehviewer.ui.screen.detail.DetailTagChip
import com.hippo.ehviewer.ui.screen.detail.DetailTopBar
import com.hippo.ehviewer.ui.screen.detail.rememberStandardDetailMenuItems
import com.hippo.ehviewer.ui.tools.readerEntryPage
import com.hippo.ehviewer.ui.tools.rememberProgressEntry
import com.hippo.ehviewer.ui.tools.resumeLabel
import com.hippo.ehviewer.util.AppHelper
import com.hippo.ehviewer.util.addTextToClipboard
import com.hippo.ehviewer.util.findActivity
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class JmDetailArgs(val albumId: Long)

/**
 * 禁漫会话内三态：下完（done >= total 且 total > 0）禁用显示已下载；
 * 正在下禁用并转圈显示「下载中」；其余显示下载可点。
 */
internal fun jmDetailDownloadUi(
    downloading: Boolean,
    downloadDone: Int,
    downloadTotal: Int,
): DetailDownloadUi = when {
    downloading -> DetailDownloadUi(
        labelRes = R.string.download_state_downloading,
        enabled = false,
        loading = true,
    )
    downloadTotal > 0 && downloadDone >= downloadTotal -> DetailDownloadUi(
        labelRes = R.string.download_state_downloaded,
        enabled = false,
    )
    else -> DetailDownloadUi(labelRes = R.string.download, enabled = true)
}

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.JmDetailScreen(
    args: JmDetailArgs,
    navigator: DestinationsNavigator,
    vm: JmDetailViewModel = viewModel { JmDetailViewModel(args.albumId) },
) = Screen(navigator) {
    DrawerHandle(true)

    val album = vm.album
    val error = vm.error
    val history by JmHistory.entries.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackBarHostState.current
    val context = LocalContext.current
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    var comments by remember { mutableStateOf<List<JmApi.JmComment>>(emptyList()) }
    var commentsLoading by remember { mutableStateOf(true) }
    var commentsTotal by remember { mutableStateOf(0) }
    var favoriteBusy by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadDone by remember { mutableStateOf(0) }
    var downloadTotal by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        JmAuth.load()
        JmHistory.load()
        vm.ensureLoaded()
        if (JmAuth.loggedIn) JmFavorites.refresh()
    }
    LaunchedEffect(args.albumId) {
        commentsLoading = true
        runCatching { JmApi.comments(args.albumId) }
            .onSuccess {
                comments = it.list
                commentsTotal = it.total
            }
        commentsLoading = false
    }
    LaunchedEffect(history) {
        vm.refreshProgress(history.firstOrNull { it.albumId == args.albumId })
    }

    fun copyText(text: String, message: String) {
        with(context) { addTextToClipboard(text) }
        scope.launch { snackbar.showSnackbar(message) }
    }
    val albumTitle = album?.let {
        it.name.takeIf { name -> name.isNotBlank() } ?: "JM${it.albumId}"
    }.orEmpty()
    val menuItems = rememberStandardDetailMenuItems(
        title = albumTitle,
        copyId = album?.let { "JM${it.albumId}" },
        // 禁漫网页站有 Cloudflare 挑战、作品链接未经验证：本轮不提供复制链接，分享只带标题。
        link = null,
        onCopy = { text, message -> copyText(text, message) },
        onShare = { text -> with(context) { AppHelper.share(findActivity(), text) } },
        onSearchByTitle = { query ->
            navigator.navigate(SourceResearchScreenDestination(source = SiteKey.JM, query = query))
        },
    )

    Scaffold(
        topBar = {
            DetailTopBar(
                title = stringResource(R.string.detail_title),
                onBack = { navigator.popBackStack() },
                actions = {
                    if (album != null) {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.more),
                            )
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
            val current = album
            val failure = error
            when {
                current != null -> {
                    val jmCode = "JM${current.albumId}"
                    val copiedIdMessage = stringResource(R.string.detail_copied_id, jmCode)
                    val copiedTagMessage = stringResource(R.string.copied_to_clipboard)
                    with(navigator) {
                        JmDetailContent(
                            album = current,
                            progress = vm.progress,
                            favorite = JmFavorites.contains(current.albumId) || current.is_favorite,
                            comments = comments,
                            commentsLoading = commentsLoading,
                            commentsTotal = commentsTotal,
                            downloading = downloading,
                            downloadDone = downloadDone,
                            downloadTotal = downloadTotal,
                            menuExpanded = menuExpanded,
                            menuItems = menuItems,
                            onDismissMenu = { menuExpanded = false },
                            onTitleLongClick = { menuExpanded = true },
                            onCopyId = { copyText(jmCode, copiedIdMessage) },
                            onCopyTag = { tag -> copyText(tag, copiedTagMessage) },
                            onSearch = { keyword ->
                                navigator.navigate(JmListScreenDestination(query = keyword))
                            },
                            onToggleFavorite = {
                                if (!favoriteBusy) {
                                    if (!JmAuth.loggedIn) {
                                        navigator.navigate(JmLoginScreenDestination)
                                    } else {
                                        favoriteBusy = true
                                        scope.launch {
                                            runCatching { JmApi.toggleFavorite(current.albumId) }
                                                .onSuccess { favorited ->
                                                    JmFavorites.mark(current.albumId, favorited)
                                                    // 双写：站内成功后再写本机一份，失败只记日志
                                                    if (favorited) {
                                                        FavoriteMirror.onFavorited(
                                                            site = Sites.JM,
                                                            gid = current.albumId,
                                                            gidText = current.albumId.toString(),
                                                            title = current.name,
                                                            thumbKey = null,
                                                        )
                                                    } else {
                                                        FavoriteMirror.onUnfavorited(Sites.JM, current.albumId)
                                                    }
                                                }
                                            favoriteBusy = false
                                        }
                                    }
                                }
                            },
                            onDownload = {
                                if (!downloading) {
                                    val chapterId = current.series.firstOrNull { it.chapterId == (vm.progress?.chapterId ?: 0) }?.chapterId
                                        ?: current.series.firstOrNull()?.chapterId
                                        ?: current.albumId
                                    downloading = true
                                    downloadDone = 0
                                    downloadTotal = current.pageCount
                                    scope.launch {
                                        JmDownloader.downloadChapter(current.albumId, chapterId) { done, total ->
                                            downloadDone = done
                                            downloadTotal = total
                                        }
                                        downloading = false
                                    }
                                }
                            },
                            onShowComments = {
                                navigator.navigate(
                                    JmCommentsScreenDestination(
                                        JmCommentsArgs(albumId = current.albumId, title = current.name),
                                    ),
                                )
                            },
                        ) { chapterId, page ->
                            navigator.navigate(
                                ReaderScreenDestination(
                                    ReaderScreenArgs.Jm(
                                        albumId = current.albumId,
                                        chapterId = chapterId,
                                        page = page,
                                    ),
                                ),
                            )
                        }
                    }
                }
                failure != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LocalizedErrorNotice(
                        raw = failure,
                        actionHandlers = mapOf(ErrorAction.RETRY to { vm.reload() }),
                        actions = listOf(ErrorAction.RETRY),
                        modifier = Modifier.padding(24.dp),
                    )
                }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JmDetailContent(
    album: JmApi.Album,
    progress: JmHistoryEntry?,
    favorite: Boolean,
    comments: List<JmApi.JmComment>,
    commentsLoading: Boolean,
    commentsTotal: Int,
    downloading: Boolean,
    downloadDone: Int,
    downloadTotal: Int,
    menuExpanded: Boolean,
    menuItems: List<DetailMenuItem>,
    onDismissMenu: () -> Unit,
    onTitleLongClick: () -> Unit,
    onCopyId: () -> Unit,
    onCopyTag: (String) -> Unit,
    onSearch: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onShowComments: () -> Unit,
    onRead: (chapterId: Long, page: Int) -> Unit,
) {
    val chapters = album.series.ifEmpty {
        listOf(JmApi.Chapter(id = "${album.albumId}", name = "", sort = 1))
    }
    LazyColumn(
        contentPadding = DetailContentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "header") {
            val jmCode = "JM${album.albumId}"
            val title = album.name.ifBlank { jmCode }
            val unitPages = stringResource(R.string.unit_pages)
            val unitChapters = stringResource(R.string.unit_chapters)
            val authorLabel = stringResource(R.string.detail_author)
            val meta = buildList {
                add(stringResource(R.string.jm_site))
                if (album.pageCount > 0) add("${album.pageCount} $unitPages")
                if (album.isSeries) add("${chapters.size} $unitChapters")
            }.joinToString(" · ")
            val infoLine = listOf(
                stringResource(R.string.detail_stats_likes, formatCount(album.likes)),
                stringResource(R.string.detail_stats_views, formatCount(album.total_views)),
            ).joinToString(" · ")
            DetailInfoHeader(
                cover = {
                    Box(
                        modifier = Modifier
                            .width(DetailStyle.coverWidth)
                            .aspectRatio(0.72f)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        AsyncImage(
                            model = JmApi.coverCandidates(album.albumId).first(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                },
                title = title,
                onTitleLongClick = onTitleLongClick,
                author = {
                    DetailAuthorRow(
                        label = authorLabel,
                        authors = album.author.map { name ->
                            DetailAuthor(name) { onSearch(name) }
                        },
                    )
                },
                meta = meta,
                displayId = jmCode,
                copyId = jmCode,
                onCopyId = onCopyId,
                infoLine = infoLine,
                titleMenu = {
                    DetailMoreMenu(
                        expanded = menuExpanded,
                        onDismiss = onDismissMenu,
                        items = menuItems,
                    )
                },
            )
        }

        // 下载 / 收藏 / 阅读，阅读是最右边的主按钮
        item(key = "actions") {
            val target = progress?.takeIf { it.chapterId > 0 }
            // 统一进度表优先（多话本：chapter 决定回哪一话）；读不到退回禁漫自己的 history
            val unified = rememberProgressEntry(SiteKey.JM, album.albumId.toString())
            val unifiedChapter = unified?.chapter?.toLongOrNull()?.takeIf { cid -> cid > 0 && chapters.any { it.chapterId == cid } }
            val resumeChapter = unifiedChapter ?: target?.chapterId
            val resumePage = unified?.page ?: target?.lastPage
            // 「重读」要真的从头：统一表有 total 时按和文案相同的判据算起始页
            val resumeStartPage = if (unified != null) {
                readerEntryPage(unified.page, unified.total)
            } else {
                (resumePage ?: 0).coerceAtLeast(0)
            }
            val unifiedLabel = if (unified != null) resumeLabel(unified.page, unified.total) else null
            val readLabel = when {
                unifiedLabel != null -> unifiedLabel
                target != null -> {
                    val chapter = chapters.firstOrNull { it.chapterId == target.chapterId }
                    val sort = chapter?.sort ?: target.chapterSort
                    if (album.isSeries) {
                        stringResource(R.string.jm_continue_chapter, sort, target.lastPage + 1)
                    } else {
                        stringResource(R.string.read_from, target.lastPage + 1)
                    }
                }
                else -> stringResource(R.string.jm_read)
            }
            DetailActionBar(
                download = jmDetailDownloadUi(downloading, downloadDone, downloadTotal),
                favorite = favorite,
                readLabel = readLabel,
                onDownload = onDownload,
                onFavorite = onToggleFavorite,
                onRead = {
                    if (resumeChapter != null) {
                        onRead(resumeChapter, resumeStartPage)
                    } else {
                        onRead(chapters.first().chapterId, 0)
                    }
                },
            )
        }

        if (album.description.isNotBlank()) {
            item(key = "description") {
                Column {
                    Text(text = "描述", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = album.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (album.tags.isNotEmpty()) {
            item(key = "tags") {
                Column {
                    Text(
                        text = stringResource(R.string.nhentai_info_tags),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        album.tags.forEach { tag ->
                            DetailTagChip(
                                text = tag,
                                onClick = { onSearch(tag) },
                                onCopy = { onCopyTag(tag) },
                            )
                        }
                    }
                }
            }
        }

        // 评论区（照 E 站：详情页只放最新一条灰卡片，点进去看全部）
        item(key = "comments-title") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = stringResource(R.string.jm_comments), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        R.string.jm_comments_count,
                        album.comment_total.ifBlank { commentsTotal.toString() },
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (commentsLoading) {
            item(key = "comments-loading") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (comments.isEmpty()) {
            item(key = "comments-empty") {
                Text(
                    text = stringResource(R.string.jm_comment_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            item(key = "comments-preview") {
                JmCommentCard(
                    comment = comments.first(),
                    onClick = onShowComments,
                )
            }
            item(key = "comments-more") {
                TextButton(onClick = onShowComments) {
                    Text(
                        text = if (comments.size > 1 || commentsTotal > 1) {
                            stringResource(
                                R.string.jm_comments_view_all,
                                album.comment_total.ifBlank { commentsTotal.toString() },
                            )
                        } else {
                            stringResource(R.string.jm_view_comments)
                        },
                    )
                }
            }
        }

        if (album.isSeries) {
            item(key = "chapter-title") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.jm_chapters),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "共 ${chapters.size} 话",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(chapters, key = { _, chapter -> chapter.id }) { index, chapter ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onRead(chapter.chapterId, 0) }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "第 ${chapter.sort.takeIf { it > 0 } ?: (index + 1)} 话",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (progress?.chapterId == chapter.chapterId) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    if (chapter.name.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = chapter.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (progress?.chapterId == chapter.chapterId && progress.lastPage > 0) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${progress.lastPage + 1}/${progress.pages}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

/** 18115 -> 18.1K，151118 -> 151.1K，1510000 -> 1.5M。 */
private fun formatCount(raw: String): String {
    val value = raw.toLongOrNull() ?: return raw.ifBlank { "0" }
    return when {
        value >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", value / 1_000_000.0)
        value >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", value / 1_000.0)
        else -> value.toString()
    }
}
