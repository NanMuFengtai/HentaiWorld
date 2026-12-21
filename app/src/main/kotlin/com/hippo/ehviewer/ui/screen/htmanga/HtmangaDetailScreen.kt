package com.hippo.ehviewer.ui.screen.htmanga

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceGalleryDetail
import com.ehviewer.core.util.launchUI
import com.hippo.ehviewer.download.DownloadManager
import com.hippo.ehviewer.download.source.sourceGalleryEntity
import com.hippo.ehviewer.favorites.LocalFavoriteToggle
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.PageErrorNotice
import com.hippo.ehviewer.ui.common.errorLoginHandler
import com.hippo.ehviewer.ui.common.finishedDownloadsHandler
import com.hippo.ehviewer.ui.common.switchSourceHandler
import com.hippo.ehviewer.ui.destinations.ReaderScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.reader.ReaderScreenArgs
import com.hippo.ehviewer.ui.screen.detail.DetailActionBar
import com.hippo.ehviewer.ui.screen.detail.DetailAuthor
import com.hippo.ehviewer.ui.screen.detail.DetailAuthorRow
import com.hippo.ehviewer.ui.screen.detail.DetailDownloadUi
import com.hippo.ehviewer.ui.screen.detail.DetailInfoHeader
import com.hippo.ehviewer.ui.screen.detail.DetailLinks
import com.hippo.ehviewer.ui.screen.detail.DetailStyle
import com.hippo.ehviewer.ui.screen.detail.DetailTagChip
import com.hippo.ehviewer.ui.screen.detail.DetailTopBar
import com.hippo.ehviewer.ui.screen.detail.DetailTopBarMoreMenu
import com.hippo.ehviewer.ui.screen.detail.detailContentPadding
import com.hippo.ehviewer.ui.screen.detail.detailDownloadUi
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
import kotlinx.coroutines.launch

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.HtmangaDetailScreen(
    args: HtmangaDetailArgs,
    navigator: DestinationsNavigator,
    vm: HtmangaDetailViewModel = viewModel { HtmangaDetailViewModel(args.id) },
) = Screen(navigator) {
    DrawerHandle(true)
    LaunchedEffect(Unit) { vm.ensureLoaded() }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackBarHostState.current
    val context = LocalContext.current
    val detail = vm.detail
    val error = vm.error
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    // 优先读统一进度表；绅士漫画原来详情页永远是「开始阅读」，没有旧值可退
    val pageCount = detail?.pages?.size ?: 0
    val unified = rememberProgressEntry(SiteKey.HTMANGA, args.id)
    val resumePage: Int? = unified?.page
    val startPage = readerEntryPage(resumePage, pageCount)
    val readLabel = resumeLabel(resumePage, pageCount)
    var favorited by remember(args.id) { mutableStateOf(false) }
    LaunchedEffect(args.id) { favorited = LocalFavoriteToggle.isFavorited(SiteKey.HTMANGA, args.id) }

    val gid = remember(args.id) { args.id.toLongOrNull() }
    val downloadState = if (gid != null) {
        DownloadManager.collectDownloadState(SiteKey.HTMANGA, gid).value
    } else {
        DownloadInfo.STATE_INVALID
    }
    val downloadInfo = gid?.let { DownloadManager.getDownloadInfo(SiteKey.HTMANGA, it) }
    val archiving = downloadInfo?.let { DownloadManager.updatedDownloadInfo(it) { archiving } } == true

    val gallery = detail?.gallery
    val title = gallery?.let {
        it.title.takeIf { value -> value.isNotBlank() } ?: "wnacg #${it.id}"
    }.orEmpty()
    val link = gallery?.id?.takeIf { it.isNotBlank() }?.let(DetailLinks::htmangaGalleryUrl)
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
            navigator.navigate(SourceResearchScreenDestination(source = SiteKey.HTMANGA, query = query))
        },
    )

    Scaffold(
        topBar = {
            DetailTopBar(
                title = stringResource(R.string.detail_title),
                onBack = { navigator.popBackStack() },
                actions = {
                    if (detail != null) {
                        DetailTopBarMoreMenu(
                            expanded = menuExpanded,
                            onExpandedChange = { menuExpanded = it },
                            items = menuItems,
                        )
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
                    PageErrorNotice(
                        raw = error.message,
                        rateLimited = error.rateLimited,
                        retryAfterSeconds = error.retryAfterSeconds,
                        rateLimitKey = error,
                        onRetry = { vm.reload() },
                        onBack = { navigator.popBackStack() },
                        hasSwitchSourceQuery = title.isNotBlank(),
                        onLogin = errorLoginHandler(navigator, SiteKey.HTMANGA),
                        onSwitchSource = switchSourceHandler(navigator, SiteKey.HTMANGA, title),
                        onViewDownloads = finishedDownloadsHandler(navigator),
                        modifier = Modifier.padding(24.dp),
                    )
                }
                detail != null -> {
                    val copiedIdMessage = stringResource(R.string.detail_copied_id, detail.gallery.id)
                    val copiedTagMessage = stringResource(R.string.copied_to_clipboard)
                    HtmangaDetailContent(
                        detail = detail,
                        startPage = startPage,
                        readLabel = readLabel,
                        downloadUi = detailDownloadUi(downloadState, archiving),
                        favorited = favorited,
                        onTitleLongClick = { menuExpanded = true },
                        onRead = { page ->
                            navigator.navigate(ReaderScreenDestination(ReaderScreenArgs.Htmanga(args.id, page)))
                        },
                        onDownload = {
                            val entity = sourceGalleryEntity(SiteKey.HTMANGA, detail.gallery, detail.pages.size)
                            if (entity == null) {
                                scope.launch { snackbar.showSnackbar("这本的 id 不是数字，暂时不能下载") }
                            } else {
                                launchUI { startDownload(false, entity) }
                            }
                        },
                        onFavorite = {
                            scope.launch {
                                when (val result = LocalFavoriteToggle.toggle(SiteKey.HTMANGA, detail.gallery, detail.pages.size)) {
                                    is LocalFavoriteToggle.Result.On -> {
                                        favorited = true
                                        snackbar.showSnackbar("已收藏（绅士漫画没有账号，只存本地）")
                                    }
                                    LocalFavoriteToggle.Result.Off -> {
                                        favorited = false
                                        snackbar.showSnackbar("已取消收藏")
                                    }
                                    is LocalFavoriteToggle.Result.Failed -> snackbar.showSnackbar(result.reason)
                                }
                            }
                        },
                        onCopyId = { copyText(detail.gallery.id, copiedIdMessage) },
                        onCopyTag = { name -> copyText(name, copiedTagMessage) },
                        onTagClick = { name ->
                            val search = detailTagSearchQuery(SiteKey.HTMANGA, null, name)
                            if (search.query.isNotBlank()) {
                                navigator.navigate(
                                    SourceResearchScreenDestination(
                                        source = SiteKey.HTMANGA,
                                        query = search.query,
                                        displayQuery = search.displayQuery,
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HtmangaDetailContent(
    detail: SourceGalleryDetail,
    startPage: Int,
    readLabel: String,
    downloadUi: DetailDownloadUi,
    favorited: Boolean,
    onTitleLongClick: () -> Unit,
    onRead: (Int) -> Unit,
    onDownload: () -> Unit,
    onFavorite: () -> Unit,
    onCopyId: () -> Unit,
    onCopyTag: (String) -> Unit,
    onTagClick: (String) -> Unit,
) {
    val gallery = detail.gallery
    val unitPages = stringResource(R.string.unit_pages)
    val uploaderLabel = stringResource(R.string.detail_uploader)
    val sourceName = stringResource(R.string.search_source_htmanga)
    val title = gallery.title.takeIf { it.isNotBlank() } ?: "wnacg #${gallery.id}"
    val uploader = detail.uploader?.takeIf { it.isNotBlank() }
    val meta = buildList {
        add(sourceName)
        add("${detail.pages.size} $unitPages")
        gallery.kind?.takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .detailContentPadding(),
    ) {
        DetailInfoHeader(
            cover = {
                HtmangaCover(
                    image = gallery.cover,
                    modifier = Modifier
                        .width(DetailStyle.coverWidth)
                        .aspectRatio(0.72f)
                        .clip(RoundedCornerShape(12.dp)),
                )
            },
            title = title,
            onTitleLongClick = onTitleLongClick,
            author = {
                DetailAuthorRow(
                    label = uploaderLabel,
                    authors = uploader?.let { listOf(DetailAuthor(it)) }.orEmpty(),
                )
            },
            meta = meta,
            displayId = gallery.id,
            copyId = gallery.id,
            onCopyId = onCopyId,
        )

        Spacer(Modifier.height(DetailStyle.blockGap))
        DetailActionBar(
            download = downloadUi,
            favorite = favorited,
            readLabel = readLabel,
            onDownload = onDownload,
            onFavorite = onFavorite,
            onRead = { onRead(startPage) },
        )

        if (gallery.tags.isNotEmpty()) {
            Spacer(Modifier.height(DetailStyle.blockGap))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                gallery.tags.forEach { tag ->
                    DetailTagChip(
                        text = tag.name,
                        onClick = { onTagClick(tag.name) },
                        onCopy = { onCopyTag(tag.name) },
                    )
                }
            }
        }
    }
}
