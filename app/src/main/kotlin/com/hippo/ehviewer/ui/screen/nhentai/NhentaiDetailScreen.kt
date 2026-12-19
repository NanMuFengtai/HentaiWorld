package com.hippo.ehviewer.ui.screen.nhentai

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ehviewer.core.files.toUri
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.ui.util.SETNodeGenerator
import com.ehviewer.core.ui.util.SharedElementBox
import com.ehviewer.core.ui.util.TransitionsVisibilityScope
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.nhentai.NhentaiApi
import com.hippo.ehviewer.nhentai.NhentaiCdn
import com.hippo.ehviewer.nhentai.NhentaiDetailCache
import com.hippo.ehviewer.nhentai.NhentaiDownload
import com.hippo.ehviewer.nhentai.NhentaiDownloads
import com.hippo.ehviewer.nhentai.NhentaiHistory
import com.hippo.ehviewer.nhentai.NhentaiImages
import com.hippo.ehviewer.nhentai.NhentaiSession
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.LocalizedErrorNotice
import com.hippo.ehviewer.ui.destinations.NhentaiAccountScreenDestination
import com.hippo.ehviewer.ui.destinations.NhentaiDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.NhentaiListScreenDestination
import com.hippo.ehviewer.ui.destinations.ReaderScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.reader.ReaderScreenArgs
import com.hippo.ehviewer.ui.screen.detail.DetailActionBar
import com.hippo.ehviewer.ui.screen.detail.DetailAuthor
import com.hippo.ehviewer.ui.screen.detail.DetailAuthorRow
import com.hippo.ehviewer.ui.screen.detail.DetailContentPadding
import com.hippo.ehviewer.ui.screen.detail.DetailDownloadUi
import com.hippo.ehviewer.ui.screen.detail.DetailInfoHeader
import com.hippo.ehviewer.ui.screen.detail.DetailLinks
import com.hippo.ehviewer.ui.screen.detail.DetailMenuItem
import com.hippo.ehviewer.ui.screen.detail.DetailMoreMenu
import com.hippo.ehviewer.ui.screen.detail.DetailPlainTag
import com.hippo.ehviewer.ui.screen.detail.DetailStyle
import com.hippo.ehviewer.ui.screen.detail.DetailTagChip
import com.hippo.ehviewer.ui.screen.detail.DetailTagGroupLabel
import com.hippo.ehviewer.ui.screen.detail.DetailTopBar
import com.hippo.ehviewer.ui.screen.detail.rememberStandardDetailMenuItems
import com.hippo.ehviewer.ui.screen.related.NhentaiRelatedRow
import com.hippo.ehviewer.ui.tools.readerEntryPage
import com.hippo.ehviewer.ui.tools.rememberProgressEntry
import com.hippo.ehviewer.ui.tools.resumeLabel
import com.hippo.ehviewer.util.AppHelper
import com.hippo.ehviewer.util.addTextToClipboard
import com.hippo.ehviewer.util.findActivity
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import okio.Path

@Serializable
data class NhentaiDetailArgs(val id: Long)

/**
 * nhentai 只有三态（没有 DownloadManager 五态）：完成、下载中、有未完成记录（可重试）、无记录。
 */
internal fun nhentaiDetailDownloadUi(
    completed: Boolean,
    downloading: Boolean,
    hasRecord: Boolean,
): DetailDownloadUi = when {
    completed -> DetailDownloadUi(R.string.download_state_downloaded, enabled = false)
    downloading -> DetailDownloadUi(R.string.download_state_downloading, enabled = false, loading = true)
    hasRecord -> DetailDownloadUi(R.string.action_retry, enabled = true)
    else -> DetailDownloadUi(R.string.download, enabled = true)
}

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.NhentaiDetailScreen(
    args: NhentaiDetailArgs,
    navigator: DestinationsNavigator,
    vm: NhentaiDetailViewModel = viewModel { NhentaiDetailViewModel(args.id) },
) = Screen(navigator) {
    DrawerHandle(true)

    val detail = vm.detail
    val coverPath = vm.cover
    val error = vm.error
    val favorited = vm.favorited
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackBarHostState.current
    val context = LocalContext.current
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    val downloads by NhentaiDownloads.items.collectAsState()
    val historyEntries by NhentaiHistory.entries.collectAsState()
    LaunchedEffect(Unit) {
        NhentaiDownloads.load()
        NhentaiHistory.load()
        vm.ensureLoaded()
    }
    val downloadRecord = downloads.firstOrNull { it.id == args.id }
    val lastPage = historyEntries.firstOrNull { it.id == args.id }?.lastPage ?: 0
    // 优先读统一进度表；读不到退回 nhentai 自己的 history.json
    val unified = rememberProgressEntry(SiteKey.NHENTAI, args.id.toString())
    val resumePage: Int? = unified?.page ?: lastPage.takeIf { it > 0 }
    val readLabel = resumeLabel(resumePage, detail?.pages?.size ?: 0)

    val downloadUi = nhentaiDetailDownloadUi(
        completed = downloadRecord?.completed == true,
        downloading = downloadRecord != null && NhentaiDownloads.isDownloading(args.id),
        hasRecord = downloadRecord != null,
    )

    fun copyText(text: String, message: String) {
        with(context) { addTextToClipboard(text) }
        scope.launch { snackbar.showSnackbar(message) }
    }
    val menuTitle = detail?.displayTitle.orEmpty()
    val menuLink = detail?.let { DetailLinks.nhentaiGalleryUrl(it.id) }
    val menuItems = rememberStandardDetailMenuItems(
        title = menuTitle,
        copyId = detail?.id?.toString(),
        link = menuLink,
        onCopy = { text, message -> copyText(text, message) },
        onShare = { text -> with(context) { AppHelper.share(findActivity(), text) } },
        onSearchByTitle = { query ->
            navigator.navigate(SourceResearchScreenDestination(source = SiteKey.NHENTAI, query = query))
        },
    )

    Scaffold(
        topBar = {
            DetailTopBar(
                title = stringResource(R.string.detail_title),
                onBack = { navigator.popBackStack() },
                actions = {
                    if (detail != null) {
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
            val current = detail
            val failure = error
            when {
                failure != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LocalizedErrorNotice(
                        raw = failure,
                        actionHandlers = mapOf(ErrorAction.RETRY to { vm.reload() }),
                        actions = listOf(ErrorAction.RETRY),
                        modifier = Modifier.padding(24.dp),
                    )
                }
                current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                else -> {
                    val copiedIdMessage = stringResource(R.string.detail_copied_id, current.id.toString())
                    val copiedTagMessage = stringResource(R.string.copied_to_clipboard)
                    with(nhentaiDetailThumbs) {
                        NhentaiDetailGrid(
                            detail = current,
                            cover = coverPath,
                            favorited = favorited,
                            downloadUi = downloadUi,
                            lastPage = lastPage,
                            resumePage = resumePage,
                            readLabel = readLabel,
                            menuExpanded = menuExpanded,
                            menuItems = menuItems,
                            onDismissMenu = { menuExpanded = false },
                            onTitleLongClick = { menuExpanded = true },
                            onToggleFavorite = {
                                if (!NhentaiSession.isSignedIn) {
                                    scope.launch {
                                        val result = snackbar.showSnackbar(
                                            message = context.getString(
                                                R.string.detail_login_to_favorite,
                                                context.getString(R.string.search_source_nhentai),
                                            ),
                                            actionLabel = context.getString(R.string.detail_go_sign_in),
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            navigator.navigate(NhentaiAccountScreenDestination)
                                        }
                                    }
                                } else {
                                    vm.toggleFavorite { navigator.navigate(NhentaiAccountScreenDestination) }
                                }
                            },
                            onDownload = { NhentaiDownloads.start(current) },
                            onRead = { index ->
                                navigator.navigate(ReaderScreenDestination(ReaderScreenArgs.Nhentai(current.id, index)))
                            },
                            related = vm.related,
                            onOpenRelated = { item ->
                                NhentaiDetailCache.warm(item.id)
                                navigator.navigate(NhentaiDetailScreenDestination(NhentaiDetailArgs(item.id)))
                            },
                            onTagClick = { tag ->
                                navigator.navigate(
                                    NhentaiListScreenDestination(
                                        NhentaiListArgs(
                                            mode = NhentaiApi.MODE_TAGGED,
                                            tagId = tag.id,
                                            tagName = tag.name,
                                        ),
                                    ),
                                )
                            },
                            onCopyId = { copyText(current.id.toString(), copiedIdMessage) },
                            onCopyTag = { name -> copyText(name, copiedTagMessage) },
                        )
                    }
                }
            }
        }
    }
}

private val TagOrder = listOf("parody", "character", "group", "artist", "language", "category", "tag")

private fun labelOf(type: String): Int = when (type) {
    "parody" -> R.string.nhentai_info_parody
    "character" -> R.string.nhentai_info_character
    "group" -> R.string.nhentai_info_group
    "artist" -> R.string.nhentai_info_artist
    "language" -> R.string.nhentai_info_language
    "category" -> R.string.nhentai_info_category
    else -> R.string.nhentai_info_tags
}

private fun formatDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(epochSeconds * 1000))
}

@Composable
context(_: SharedTransitionScope, _: TransitionsVisibilityScope, _: SETNodeGenerator)
private fun NhentaiDetailGrid(
    detail: NhentaiApi.Detail,
    cover: Path?,
    favorited: Boolean?,
    downloadUi: DetailDownloadUi,
    lastPage: Int,
    resumePage: Int?,
    readLabel: String,
    menuExpanded: Boolean,
    menuItems: List<DetailMenuItem>,
    onDismissMenu: () -> Unit,
    onTitleLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onRead: (Int) -> Unit,
    onTagClick: (NhentaiApi.Tag) -> Unit,
    onCopyId: () -> Unit,
    onCopyTag: (String) -> Unit,
    related: List<NhentaiApi.GalleryItem>,
    onOpenRelated: (NhentaiApi.GalleryItem) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = DetailContentPadding,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            NhentaiInfoHeader(
                detail = detail,
                cover = cover,
                menuExpanded = menuExpanded,
                menuItems = menuItems,
                onDismissMenu = onDismissMenu,
                onTitleLongClick = onTitleLongClick,
                onTagClick = onTagClick,
                onCopyId = onCopyId,
            )
        }
        item(key = "actions", span = { GridItemSpan(maxLineSpan) }) {
            // 下载 / 收藏 / 阅读 三个按钮并排：阅读放最右手边（拇指位），和用户习惯一致
            DetailActionBar(
                download = downloadUi,
                favorite = favorited == true,
                readLabel = readLabel,
                onDownload = onDownload,
                onFavorite = onToggleFavorite,
                onRead = { onRead(readerEntryPage(resumePage, detail.pages.size)) },
            )
        }
        if (detail.tags.isNotEmpty()) {
            item(key = "tags", span = { GridItemSpan(maxLineSpan) }) {
                TagGroups(detail.tags, onTagClick, onCopyTag)
            }
        }
        if (detail.pages.isNotEmpty()) {
            item(key = "preview-title", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.nhentai_preview),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
            }
            itemsIndexed(detail.pages) { index, page ->
                PreviewItem(
                    url = NhentaiCdn.thumb(page.thumbnail),
                    number = index + 1,
                    read = lastPage > 0 && index <= lastPage,
                    onClick = { onRead(index) },
                )
            }
        }
        if (related.isNotEmpty()) {
            item(key = "related", span = { GridItemSpan(maxLineSpan) }) {
                NhentaiRelatedRow(items = related, onOpen = onOpenRelated)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
context(_: SharedTransitionScope, _: TransitionsVisibilityScope, _: SETNodeGenerator)
private fun NhentaiInfoHeader(
    detail: NhentaiApi.Detail,
    cover: Path?,
    menuExpanded: Boolean,
    menuItems: List<DetailMenuItem>,
    onDismissMenu: () -> Unit,
    onTitleLongClick: () -> Unit,
    onTagClick: (NhentaiApi.Tag) -> Unit,
    onCopyId: () -> Unit,
) {
    val japanese = detail.title.japanese
    val subtitle = japanese?.takeIf { it.isNotBlank() && it != detail.title.english }
    // 作者：artist 优先，没有则 group；tag_id 无效的退回普通文字，避免假结果
    val artists = detail.tags.filter { it.type == "artist" }.ifEmpty {
        detail.tags.filter { it.type == "group" }
    }
    val pages = detail.num_pages.takeIf { it > 0 } ?: detail.pages.size
    val unitPages = stringResource(R.string.unit_pages)
    val meta = buildList {
        add(stringResource(R.string.search_source_nhentai))
        if (pages > 0) add("$pages $unitPages")
    }.joinToString(" · ")
    val uploaded = formatDate(detail.upload_date)
    val favorites = stringResource(R.string.detail_stats_favorites, formatCount(detail.num_favorites))
    val infoLine = listOfNotNull(uploaded.takeIf { it.isNotEmpty() }, favorites).joinToString(" · ")

    DetailInfoHeader(
        cover = {
            SharedElementBox(key = nhentaiCoverKey(detail.id), shape = ShapeDefaults.Medium) {
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .aspectRatio(0.72f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    AsyncImage(
                        model = cover?.toUri() ?: NhentaiCdn.thumb(detail.thumbnail.path),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        },
        title = detail.displayTitle,
        onTitleLongClick = onTitleLongClick,
        subtitle = subtitle,
        author = {
            DetailAuthorRow(
                label = stringResource(R.string.detail_author),
                authors = artists.map { tag ->
                    DetailAuthor(
                        name = tag.name,
                        onClick = if (tag.id > 0) ({ onTagClick(tag) }) else null,
                    )
                },
            )
        },
        meta = meta,
        displayId = detail.id.toString(),
        copyId = detail.id.toString(),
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

/** 18115 -> 18.1K，151118 -> 151.1K，1510000 -> 1.5M。 */
private fun formatCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagGroups(
    tags: List<NhentaiApi.Tag>,
    onTagClick: (NhentaiApi.Tag) -> Unit,
    onCopyTag: (String) -> Unit,
) {
    val groups = tags.groupBy { it.type }.toList()
        .sortedBy { (type, _) -> TagOrder.indexOf(type).let { if (it < 0) TagOrder.size else it } }
    Column {
        groups.forEach { (type, list) ->
            // E 站那种一行一组：左边类型胶囊（蓝底），右边这一组的标签值（粉底）自动换行
            Row(modifier = Modifier.fillMaxWidth()) {
                DetailTagGroupLabel(
                    text = stringResource(labelOf(type)),
                    modifier = Modifier.padding(4.dp),
                )
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    list.forEach { tag ->
                        if (tag.id > 0) {
                            DetailTagChip(
                                text = tag.name,
                                onClick = { onTagClick(tag) },
                                onCopy = { onCopyTag(tag.name) },
                            )
                        } else {
                            DetailPlainTag(text = tag.name)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewItem(url: String, number: Int, read: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .aspectRatio(0.72f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = url,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Text(
            text = "$number",
            style = MaterialTheme.typography.labelSmall,
            color = if (read) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.BottomEnd).background(MaterialTheme.colorScheme.surface).padding(horizontal = 4.dp),
        )
    }
}
