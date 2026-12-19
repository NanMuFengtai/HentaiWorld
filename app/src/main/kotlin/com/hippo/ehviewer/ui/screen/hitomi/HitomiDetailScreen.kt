package com.hippo.ehviewer.ui.screen.hitomi

import androidx.compose.animation.AnimatedVisibilityScope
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceGalleryDetail
import com.ehviewer.core.source.SourceTag
import com.ehviewer.core.util.launchUI
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.download.DownloadManager
import com.hippo.ehviewer.download.source.sourceGalleryEntity
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.favorites.LocalFavoriteToggle
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.LocalizedErrorNotice
import com.hippo.ehviewer.ui.destinations.HitomiDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.HitomiListScreenDestination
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
import com.hippo.ehviewer.ui.screen.detail.DetailStyle
import com.hippo.ehviewer.ui.screen.detail.DetailTagChip
import com.hippo.ehviewer.ui.screen.detail.DetailTagGroupLabel
import com.hippo.ehviewer.ui.screen.detail.DetailTopBar
import com.hippo.ehviewer.ui.screen.detail.detailDownloadUi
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.HitomiDetailScreen(
    args: HitomiDetailArgs,
    navigator: DestinationsNavigator,
    vm: HitomiDetailViewModel = viewModel { HitomiDetailViewModel(args.id) },
) = Screen(navigator) {
    DrawerHandle(true)
    LaunchedEffect(Unit) { vm.ensureLoaded() }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackBarHostState.current
    val context = LocalContext.current
    val detail = vm.detail
    val error = vm.error
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    // 进度走 Room 的 Flow：从阅读器退回来按钮立刻变「续读 N」，不用重新拉详情
    val gid = remember(args.id) { args.id.toLongOrNull() }
    val savedPage by remember(gid) {
        if (gid == null) flowOf(0) else EhDB.getReadProgressFlow(SiteKey.HITOMI, gid)
    }.collectAsState(0)
    val pageCount = detail?.pages?.size ?: 0
    // 优先读统一进度表（ProgressStore），读不到退回 hitomi 原来的 Room 记录
    val unified = rememberProgressEntry(SiteKey.HITOMI, args.id)
    val resumePage: Int? = unified?.page ?: savedPage.takeIf { it > 0 }
    val startPage = readerEntryPage(resumePage, pageCount)
    val readLabel = resumeLabel(resumePage, pageCount)
    // 收藏状态跟着库走：进来读一次，点完按写入结果改，别让按钮和实际数据打架
    var favorited by remember(args.id) { mutableStateOf(false) }
    LaunchedEffect(args.id) { favorited = LocalFavoriteToggle.isFavorited(SiteKey.HITOMI, args.id) }

    val downloadState = if (gid != null) {
        DownloadManager.collectDownloadState(SiteKey.HITOMI, gid).value
    } else {
        DownloadInfo.STATE_INVALID
    }
    val downloadInfo = gid?.let { DownloadManager.getDownloadInfo(SiteKey.HITOMI, it) }
    val archiving = downloadInfo?.let { DownloadManager.updatedDownloadInfo(it) { archiving } } == true

    val gallery = detail?.gallery
    val title = gallery?.let {
        it.title.takeIf { value -> value.isNotBlank() } ?: "hitomi #${it.id}"
    }.orEmpty()
    val link = gallery?.id?.takeIf { it.isNotBlank() }?.let(DetailLinks::hitomiGalleryUrl)
    fun copyText(text: String, message: String) {
        with(context) { addTextToClipboard(text) }
        scope.launch { snackbar.showSnackbar(message) }
    }
    val menuItems = rememberStandardDetailMenuItems(
        title = title,
        copyId = gallery?.id,
        link = link,
        onCopy = { text, message -> copyText(text, message) },
        onShare = { text -> with(context) { AppHelper.share(findActivity(), text) } },
        onSearchByTitle = { query ->
            navigator.navigate(SourceResearchScreenDestination(source = SiteKey.HITOMI, query = query))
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
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                detail == null && vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                detail == null && error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LocalizedErrorNotice(
                        raw = error,
                        actionHandlers = mapOf(ErrorAction.RETRY to { vm.reload() }),
                        actions = listOf(ErrorAction.RETRY),
                        modifier = Modifier.padding(24.dp),
                    )
                }
                detail != null -> {
                    val copiedIdMessage = stringResource(R.string.detail_copied_id, detail.gallery.id)
                    val copiedTagMessage = stringResource(R.string.copied_to_clipboard)
                    HitomiDetailContent(
                        detail = detail,
                        related = vm.related,
                        startPage = startPage,
                        readLabel = readLabel,
                        downloadUi = detailDownloadUi(downloadState, archiving),
                        favorited = favorited,
                        menuExpanded = menuExpanded,
                        menuItems = menuItems,
                        onDismissMenu = { menuExpanded = false },
                        onTitleLongClick = { menuExpanded = true },
                        onOpenGallery = { id -> navigator.navigate(HitomiDetailScreenDestination(HitomiDetailArgs(id))) },
                        onTag = { tag -> navigateTag(navigator, tag) },
                        onAuthor = { name -> navigateTag(navigator, SourceTag("artist", name)) },
                        onCopyId = { copyText(detail.gallery.id, copiedIdMessage) },
                        onCopyTag = { name -> copyText(name, copiedTagMessage) },
                        onRead = { page ->
                            if (detail.gallery.hasVideo) {
                                scope.launch { snackbar.showSnackbar("视频画廊，本批不支持播放") }
                            } else {
                                navigator.navigate(ReaderScreenDestination(ReaderScreenArgs.Hitomi(args.id, page)))
                            }
                        },
                        onFavorite = {
                            scope.launch {
                                when (val result = LocalFavoriteToggle.toggle(SiteKey.HITOMI, detail.gallery, detail.pages.size)) {
                                    is LocalFavoriteToggle.Result.On -> {
                                        favorited = true
                                        snackbar.showSnackbar("已收藏（hitomi 没有账号，只存本地）")
                                    }
                                    LocalFavoriteToggle.Result.Off -> {
                                        favorited = false
                                        snackbar.showSnackbar("已取消收藏")
                                    }
                                    is LocalFavoriteToggle.Result.Failed -> snackbar.showSnackbar(result.reason)
                                }
                            }
                        },
                        onDownload = {
                            val entity = sourceGalleryEntity(SiteKey.HITOMI, detail.gallery, detail.pages.size)
                            if (entity == null) {
                                scope.launch { snackbar.showSnackbar("这本的 id 不是数字，暂时不能下载") }
                            } else {
                                launchUI { startDownload(false, entity) }
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun navigateTag(navigator: DestinationsNavigator, tag: SourceTag) {
    navigator.navigate(
        HitomiListScreenDestination(
            HitomiListArgs(
                mode = HITOMI_MODE_TAGS,
                tagNamespace = tag.namespace,
                tagName = tag.name,
            ),
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HitomiDetailContent(
    detail: SourceGalleryDetail,
    related: List<SourceGallery>,
    startPage: Int,
    readLabel: String,
    downloadUi: DetailDownloadUi,
    favorited: Boolean,
    menuExpanded: Boolean,
    menuItems: List<DetailMenuItem>,
    onDismissMenu: () -> Unit,
    onTitleLongClick: () -> Unit,
    onOpenGallery: (String) -> Unit,
    onTag: (SourceTag) -> Unit,
    onAuthor: (String) -> Unit,
    onCopyId: () -> Unit,
    onCopyTag: (String) -> Unit,
    onRead: (Int) -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
) {
    val gallery = detail.gallery
    val unitPages = stringResource(R.string.unit_pages)
    val authorLabel = stringResource(R.string.detail_author)
    val sourceName = stringResource(R.string.search_source_hitomi)
    val title = gallery.title.takeIf { it.isNotBlank() } ?: "hitomi #${gallery.id}"
    val pages = gallery.pageCount.takeIf { it > 0 } ?: detail.pages.size
    val meta = buildList {
        add(sourceName)
        gallery.language?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (pages > 0) add("$pages $unitPages")
        gallery.kind?.takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ")
    val published = gallery.publishedAt?.let {
        it.toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
    }

    LazyColumn(
        contentPadding = DetailContentPadding,
        verticalArrangement = Arrangement.spacedBy(DetailStyle.blockGap),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "header") {
            DetailInfoHeader(
                cover = {
                    HitomiCover(
                        image = gallery.cover,
                        modifier = Modifier
                            .width(DetailStyle.coverWidth)
                            .aspectRatio(0.72f)
                            .clip(MaterialTheme.shapes.medium),
                    )
                },
                title = title,
                onTitleLongClick = onTitleLongClick,
                author = {
                    DetailAuthorRow(
                        label = authorLabel,
                        authors = detail.artists.map { name -> DetailAuthor(name) { onAuthor(name) } },
                    )
                },
                meta = meta,
                displayId = gallery.id,
                copyId = gallery.id,
                onCopyId = onCopyId,
                infoLine = published,
                titleMenu = {
                    DetailMoreMenu(
                        expanded = menuExpanded,
                        onDismiss = onDismissMenu,
                        items = menuItems,
                    )
                },
            )
        }

        if (gallery.hasVideo) {
            item(key = "video") {
                Text(
                    text = "视频画廊：本批只展示信息，不支持播放。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "actions") {
            DetailActionBar(
                download = downloadUi,
                favorite = favorited,
                readLabel = readLabel,
                readEnabled = detail.pages.isNotEmpty(),
                onDownload = onDownload,
                onFavorite = onFavorite,
                onRead = { onRead(startPage) },
            )
        }

        val grouped = gallery.tags.groupBy { it.namespace }
        if (grouped.isNotEmpty()) {
            item(key = "tags-title") {
                Text(
                    text = stringResource(R.string.nhentai_info_tags),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            grouped.forEach { (namespace, tags) ->
                item(key = "tags-$namespace") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        DetailTagGroupLabel(text = namespace)
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            tags.forEach { tag ->
                                DetailTagChip(
                                    text = tag.name,
                                    onClick = { onTag(tag) },
                                    onCopy = { onCopyTag(tag.name) },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (detail.relatedIds.isNotEmpty() && related.isNotEmpty()) {
            item(key = "related-title") {
                Text(
                    text = stringResource(R.string.gallery_related),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            item(key = "related") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(related, key = { it.id }) { item ->
                        Column(
                            modifier = Modifier
                                .width(104.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onOpenGallery(item.id) },
                        ) {
                            HitomiCover(
                                image = item.cover,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f)
                                    .clip(MaterialTheme.shapes.medium),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
