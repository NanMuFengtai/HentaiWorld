package com.hippo.ehviewer.ui.screen

import android.content.Context
import android.view.ViewConfiguration
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NewLabel
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.fork.SwipeToDismissBox
import androidx.compose.material3.fork.SwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import arrow.core.partially1
import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.files.delete
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.TagNamespace
import com.ehviewer.core.ui.component.FAB_ANIMATE_TIME
import com.ehviewer.core.ui.component.FabLayout
import com.ehviewer.core.ui.component.FastScrollLazyColumn
import com.ehviewer.core.ui.component.FastScrollLazyVerticalStaggeredGrid
import com.ehviewer.core.ui.component.LocalSideSheetState
import com.ehviewer.core.ui.component.ProvideSideSheetContent
import com.ehviewer.core.ui.icons.EhIcons
import com.ehviewer.core.ui.icons.big.Download
import com.ehviewer.core.ui.util.HapticFeedbackType
import com.ehviewer.core.ui.util.asyncState
import com.ehviewer.core.ui.util.ifTrueThen
import com.ehviewer.core.ui.util.rememberHapticFeedback
import com.ehviewer.core.ui.util.takeAndClear
import com.ehviewer.core.ui.util.thenIf
import com.ehviewer.core.util.launch
import com.ehviewer.core.util.launchIO
import com.ehviewer.core.util.mapToLongArray
import com.ehviewer.core.util.onEachLatest
import com.ehviewer.core.util.withNonCancellableContext
import com.ehviewer.core.util.withUIContext
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.asMutableState
import com.hippo.ehviewer.client.EhTagDatabase
import com.hippo.ehviewer.collectAsState
import com.hippo.ehviewer.download.DownloadManager
import com.hippo.ehviewer.download.DownloadService
import com.hippo.ehviewer.download.DownloadsFilterMode
import com.hippo.ehviewer.download.SortMode
import com.hippo.ehviewer.download.downloadDir
import com.hippo.ehviewer.download.initialDownloadLabel
import com.hippo.ehviewer.download.sanitizeDownloadLabel
import com.hippo.ehviewer.download.source.DownloadPageReconcile
import com.hippo.ehviewer.download.tempDownloadDir
import com.hippo.ehviewer.progress.readingProgressTargetOf
import com.hippo.ehviewer.progress.resetReadingProgress
import com.hippo.ehviewer.spider.SpiderQueen
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.destinations.DownloadsScreenDestination
import com.hippo.ehviewer.ui.destinations.SourcePagerScreenDestination
import com.hippo.ehviewer.ui.main.DownloadCard
import com.hippo.ehviewer.ui.main.GalleryInfoGridItem
import com.hippo.ehviewer.ui.navToDetail
import com.hippo.ehviewer.ui.navToReader
import com.hippo.ehviewer.ui.navToReaderChapter
import com.hippo.ehviewer.ui.showMoveDownloadLabelList
import com.hippo.ehviewer.ui.tools.DialogState
import com.hippo.ehviewer.ui.tools.awaitConfirmationOrCancel
import com.hippo.ehviewer.ui.tools.awaitInputText
import com.hippo.ehviewer.ui.tools.awaitSelectAction
import com.hippo.ehviewer.ui.tools.awaitSelectItemWithCheckBox
import com.hippo.ehviewer.util.LogPolicy
import com.hippo.ehviewer.util.awaitActivityResult
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import moe.tarsin.navigate
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.DownloadsScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    // 规模测试的基线打点：从导航到本页第一次组合花了多久（100 本时离线/在线都不该超过几百毫秒）
    LaunchedEffect(Unit) { com.hippo.ehviewer.util.AppLog.i("DOWNLOAD-PAGE", "first composition") }
    // 帧打点（debug only）：软件渲染的模拟器静止就 80%+ janky，换 GPU/真机后直接看这行
    LaunchedEffect(Unit) {
        com.hippo.ehviewer.util.FrameJankProbe.enabled = com.hippo.ehviewer.BuildConfig.DEBUG
        com.hippo.ehviewer.util.FrameJankProbe.run()
    }
    var gridView by Settings.gridView.asMutableState()
    var sortMode by Settings.downloadSortMode.asMutableState()
    val filterMode by Settings.downloadFilterMode.collectAsState { DownloadsFilterMode.from(it) }
    val showProgress by Settings.showReadingProgress.collectAsState()
    // null 表示「用户没选过」，而冷启动时它是「没有标签/没有画师」那个桶，会一条都不显示；
    // 首帧按「全部」处理，带标签的下载才看得见（restart 后也不会又空回去）。
    var filterState by rememberSerializable {
        mutableStateOf(DownloadsFilterState(filterMode, initialDownloadLabel(Settings.recentDownloadLabel.value)))
    }
    // 单调递增的刷新版本号：同一帧内多次 refreshDownloads() 也必须得到不同的值，
    // 布尔取反会在同帧两次刷新时相互抵消，Compose 看不到变化就不重组。
    var refreshVersion by rememberSaveable { mutableIntStateOf(0) }
    var downloadSignature by remember { mutableStateOf<Set<DownloadSignatureEntry>?>(null) }
    var isLoading by rememberSaveable { mutableStateOf(true) }
    // 启动对账是否已经跑完：跑完再显示卡片，否则首帧会先画「未启动」再跳成「已暂停」
    var reconciled by rememberSaveable { mutableStateOf(false) }
    var searchBarExpanded by rememberSaveable { mutableStateOf(false) }
    var searchBarOffsetY by remember { mutableIntStateOf(0) }
    val animateItems by Settings.animateItems.collectAsState()

    var fabExpanded by remember { mutableStateOf(false) }
    var fabHidden by remember { mutableStateOf(false) }
    // 多选态：只存 gid（要 DownloadInfo 时从当前列表里取），两套布局共用同一份状态
    var selection by remember { mutableStateOf(DownloadSelectionState()) }
    val selectMode = selection.active
    // 删除/重新下载确认框的目标列表；null 为不显示。
    var deleteTargets by remember { mutableStateOf<List<DownloadInfo>?>(null) }
    var redownloadTarget by remember { mutableStateOf<DownloadInfo?>(null) }

    /**
     * 列表成员 / 标签 / 状态变了之后统一走这里：先记下新签名，再切换快照键。
     * `remember(filterState, refreshVersion)` 会重建可见列表，计数也在同一次重组里重算。
     */
    fun refreshDownloads() {
        if (DownloadManager.isInitialized) {
            downloadSignature = downloadSignatureOf(DownloadManager.downloadInfoList)
        }
        refreshVersion = nextDownloadRefreshVersion(refreshVersion)
    }

    val exportContext = LocalContext.current
    val snackbarHostState = LocalSnackBarHostState.current
    // 在组合期就把文案取出来：在 composable 作用域里通过 LocalContext 读资源会被
    // lint（LocalContextGetResourceValueCall）判为配置变化时可能过期。
    val exportPickDirHint = stringResource(com.ehviewer.core.i18n.R.string.export_pick_dir_hint)

    // 批量导出：选目录 → 建任务 → 交给 WorkManager 跑，页面退出也不会断
    suspend fun exportSelected(infoList: List<DownloadInfo>) {
        com.hippo.ehviewer.util.AppLog.i("EXPORT_DIAG", "exportSelected enter n=${infoList.size} gids=${infoList.map { it.gid }}")
        // FabLayout 在 Dispatchers.Default 上调 onClick，Toast 必须有 Looper 才能构造
        withUIContext {
            android.widget.Toast.makeText(
                exportContext,
                exportPickDirHint,
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
        com.hippo.ehviewer.util.AppLog.i("EXPORT_DIAG", "toast shown, about to launch SAF")
        // FAB 收起会让组合 scope 取消，SAF 返回时协程已经死了；这段必须不可取消
        val picked = runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                with(exportContext) {
                    awaitActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(), null)
                }
            }
        }.onFailure {
            com.hippo.ehviewer.util.AppLog.e("EXPORT_DIAG", "SAF await failed: ${it.javaClass.simpleName}", it)
        }.getOrNull()
        val uri = picked ?: run {
            com.hippo.ehviewer.util.AppLog.i("EXPORT_DIAG", "SAF returned null (cancelled)")
            return
        }
        com.hippo.ehviewer.util.AppLog.i(
            "EXPORT_DIAG",
            "SAF returned uri=${LogPolicy.originOf(uri.toString())}",
        )
        runCatching {
            exportContext.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        val items = infoList.map {
            com.ehviewer.core.export.ExportItem(
                site = it.site,
                gid = it.gid,
                title = it.title,
                dirname = it.dirname,
                pages = it.pages,
            )
        }
        val jobId = com.hippo.ehviewer.export.ExportRunner.createJob(
            items,
            uri,
            com.ehviewer.core.export.ConflictPolicy.fromValue(Settings.exportConflictPolicy.value),
        )
        com.hippo.ehviewer.export.ExportWorker.enqueue(exportContext, jobId)
        withUIContext {
            android.widget.Toast.makeText(
                exportContext,
                "已排队导出 ${items.size} 本，可在「下载设置 → 导出记录」看进度与失败清单",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    val density = LocalDensity.current
    val canTranslate = Settings.showTagTranslations.value && EhTagDatabase.translatable && EhTagDatabase.initialized
    val ehTags = EhTagDatabase.takeIf { canTranslate }
    fun getTranslation(tag: String) = ehTags?.run {
        getTranslation(TagNamespace.Artist.prefix, tag) ?: getTranslation(TagNamespace.Cosplayer.prefix, tag)
    } ?: tag
    val positionalThreshold = SwipeToDismissBoxDefaults.positionalThreshold
    val allName = stringResource(R.string.download_all)
    val defaultName = stringResource(R.string.default_download_label_name)
    val unknownName = stringResource(R.string.unknown_artists)
    val emptyLabelName = when (filterMode) {
        DownloadsFilterMode.ARTIST -> unknownName
        DownloadsFilterMode.CUSTOM -> defaultName
    }
    val title = stringResource(
        R.string.scene_download_title,
        with(filterState) {
            when (label) {
                "" -> allName
                null -> emptyLabelName
                else -> if (mode == DownloadsFilterMode.ARTIST) getTranslation(label) else label
            }
        },
    )
    val hint = stringResource(R.string.search_bar_hint, title)
    // 「搜索词 + 标签/作者/自定义筛选」之后的列表，状态筛选条与计数都基于它；
    // 切状态只收窄可见列表，不改变各状态计数。
    val baseList = if (DownloadManager.isInitialized) {
        remember(filterState.mode, filterState.label, filterState.keyword, refreshVersion) {
            DownloadManager.downloadInfoList.filter { filterState.matchesBase(it) }
        }
    } else {
        remember { emptyList() }
    }
    // 必须带上 refreshVersion：baseList 是新 List，但状态原地变了之后元素引用与顺序不变，
    // remember 的 equals 会把新 List 当成旧值，导致停掉任务后卡片还留在旧状态筛选里。
    val list = remember(baseList, filterState.status, refreshVersion) {
        baseList.filterTo(mutableStateListOf()) { filterState.status.matches(it) }
    }
    val statusCounts = remember(baseList, refreshVersion) { downloadStatusCounts(baseList) }

    // 打开下载页时对每条记录做一次「页数 vs 磁盘」对账：下载目录被外部删掉之后，
    // 卡片会一直写着旧的「6P」而点进去是空的。可重入、在 IO、只在进入页面时跑一次。
    LaunchedEffect(DownloadManager.isInitialized) {
        if (DownloadManager.isInitialized) {
            DownloadPageReconcile.run(DownloadManager.downloadInfoList)
        }
        // 没初始化也要放行，否则 loading 永远不消失
        reconciled = true
        if (DownloadManager.isInitialized) {
            // 对账可能把空目录记录撤掉；先按最终内存列表刷新一次，再接上后台变更通知。
            refreshDownloads()
            DownloadManager.notifyFlow.collect {
                if (downloadSignatureOf(DownloadManager.downloadInfoList) != downloadSignature) {
                    refreshDownloads()
                }
            }
        }
    }
    LaunchedEffect(reconciled, refreshVersion) {
        if (!isLoading) return@LaunchedEffect
        // 等启动对账跑完：卡片首帧就该是「已暂停 · 18/24」，
        // 而不是先画「未启动」等 notifyFlow 回来再跳。等不到也别拖白屏（400ms 上限）。
        var waited = 0
        while (!reconciled && waited < 400) {
            delay(16)
            waited += 16
        }
        delay(200)
        isLoading = false
    }

    // 选中项只记 site:gid 复合键，取 DownloadInfo 永远以当前列表为准：过滤条件一变，
    // 就不会剩下一堆「已选 3、只看得见 1 本」的幽灵选中（批量删除会删到看不见的书）
    fun selectedInfos(): List<DownloadInfo> = list.filter { selection.contains(it.selectionKey) }

    /**
     * 多选态的可观测性：每次进入/退出/变更都打一行 `DownloadSelection:`。
     *
     * 质检这两轮在模拟器上用 `input motionevent` / `input swipe` 长按都进不了选择态，
     * 光看界面分不清「手势没送到 Compose」还是「送到了又被谁清掉」。so 每个退出点都带 reason，
     * 一眼能看出是哪个回调清空的。
     */
    fun exitSelection(reason: String) {
        if (selection.active) {
            com.hippo.ehviewer.util.AppLog.i("DownloadSelection", "exit reason=$reason count=${selection.count}")
        }
        selection = selection.exit()
    }

    /**
     * #27/#26 共用删除执行：先清可选阅读进度，再停止任务并移除记录；勾选本地文件时删目录并清 dirname。
     * 删除范围只来自弹窗确认时的条目列表，之后列表/选中态怎么变都不影响本次范围。
     */
    fun performDelete(infos: List<DownloadInfo>, deleteFiles: Boolean, clearProgress: Boolean) {
        deleteTargets = null
        exitSelection("deleteConfirmed")
        val count = infos.size
        val deletedMessage = exportContext.getString(R.string.downloads_deleted_count, count)
        val failedMessage = exportContext.getString(R.string.downloads_delete_failed)
        launch {
            var failure: Throwable? = null
            try {
                // 用户已确认的破坏性操作：离开页面/旋屏不能取消到一半，整段在 NonCancellable + IO 里跑完。
                withContext(NonCancellable + Dispatchers.IO) {
                    if (clearProgress) {
                        // 清进度失败按删除失败处理，不继续删记录、不假报「已删除」。
                        resetReadingProgress(infos.map { readingProgressTargetOf(it) }).getOrThrow()
                    }
                    DownloadManager.deleteRangeDownload(infos)
                    if (deleteFiles) {
                        infos.forEach { info ->
                            // deleteRangeDownload 只同步 stop；删目录前等 spider 收尾写完，避免竞争残留文件。
                            SpiderQueen.awaitDownloadCleanup(info.gid)
                            info.downloadDir?.delete()
                            info.tempDownloadDir?.delete()
                            EhDB.removeDownloadDirname(info.site, info.gid)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                failure = t
                com.hippo.ehviewer.util.AppLog.e("DownloadDelete", "delete failed", t)
            }
            // 无论成功失败都刷新列表；Selection 已在确认时退出。
            refreshDownloads()
            snackbarHostState.showSnackbar(if (failure == null) deletedMessage else failedMessage)
        }
    }
    fun selectItem(info: DownloadInfo, how: String, mode: String) {
        val before = selection.count
        val key = info.selectionKey
        selection = selection.select(key)
        com.hippo.ehviewer.util.AppLog.i(
            "DownloadSelection",
            "select key=$key how=$how mode=$mode count=$before->${selection.count} active=${selection.active}",
        )
    }
    fun toggleItem(info: DownloadInfo, how: String, mode: String) {
        val before = selection.count
        val key = info.selectionKey
        selection = selection.toggle(key)
        com.hippo.ehviewer.util.AppLog.i(
            "DownloadSelection",
            "toggle key=$key how=$how mode=$mode count=$before->${selection.count} active=${selection.active}",
        )
    }
    // 状态每次变化都留痕：如果日志里出现 1->0，就说明确实进了又被打掉，reason 会告诉你被谁打掉
    LaunchedEffect(selection) {
        com.hippo.ehviewer.util.AppLog.i("DownloadSelection", "state count=${selection.count} active=${selection.active}")
    }
    LaunchedEffect(filterState, list.size) {
        if (list.isEmpty()) {
            exitSelection("listEmpty")
        } else {
            val kept = selection.retain(list.map { it.selectionKey })
            if (kept.count != selection.count) {
                com.hippo.ehviewer.util.AppLog.i("DownloadSelection", "retain 丢掉看不见的选中项 ${selection.count}->${kept.count}")
            }
            selection = kept
        }
    }

    val newLabel = stringResource(R.string.new_label_title)
    val renameLabel = stringResource(R.string.rename_label_title)
    val labelsStr = stringResource(R.string.download_labels)
    val labelEmpty = stringResource(R.string.label_text_is_empty)
    val defaultInvalid = stringResource(R.string.label_text_is_invalid)
    val labelExists = stringResource(R.string.label_text_exist)
    // 计数只有一份口径：从**列表本身**算（含无标签的行），不再走数据库聚合。
    // 数据库那条 `GROUP BY LABEL` 数不到无标签的 8 本，于是「全部 [101]」和列表 109 对不上。
    // 成员/标签/状态变化后由 refreshDownloads() 递增 refreshVersion 触发重算；
    // 不能只靠 derivedStateOf 读普通 MutableList——增删不会让它失效，空态就会卡在旧 totalCount。
    val labelCounts = remember(refreshVersion) { downloadCounts(DownloadManager.downloadInfoList.toList()) }
    val artistBuckets = remember(refreshVersion) { artistCounts(DownloadManager.downloadInfoList.toList()) }
    val downloadsCount = when (filterMode) {
        DownloadsFilterMode.CUSTOM -> labelCounts.byLabel
        DownloadsFilterMode.ARTIST -> artistBuckets
    }
    val artistList = remember(artistBuckets) {
        artistBuckets.keys.mapNotNull { artist -> artist?.let { it to it } }
    }
    val labelList by remember {
        derivedStateOf {
            DownloadManager.labelList.map { it.id!! to it.label }
        }
    }
    // DataStore 里的标签名可能已经不在库里（删标签、换库、清了应用数据却留着设置）：
    // 那个过滤条件会把整页写成空的，这里回落到「全部」并写回去，别让用户重启也看不到卡片。
    LaunchedEffect(DownloadManager.isInitialized, labelList, artistList, filterState.label, filterMode) {
        if (!DownloadManager.isInitialized) return@LaunchedEffect
        // CUSTOM 比标签名，ARTIST 比画师名——用错一组会把用户的过滤条件误清掉。
        // 可选值取内存里的数据（DownloadManager 初始化时已同步从库里读好），
        // 这样「空」只可能表示库里真没有，不是「还没读到」。
        val available = when (filterMode) {
            DownloadsFilterMode.CUSTOM -> DownloadManager.labelList.map { it.label }
            DownloadsFilterMode.ARTIST ->
                DownloadManager.downloadInfoList
                    .flatMap { info -> info.artistInfoList.map { it.artist } }
                    .toSet()
        }
        val resolved = sanitizeDownloadLabel(filterState.label, available)
        if (resolved != filterState.label) {
            com.hippo.ehviewer.util.AppLog.w("DOWNLOADS", "label ${filterState.label} 已不在库里，回「全部」")
            filterState = filterState.copy(label = resolved)
            Settings.recentDownloadLabel.value = resolved
        }
    }
    val groupList = when (filterMode) {
        DownloadsFilterMode.CUSTOM -> labelList
        DownloadsFilterMode.ARTIST -> artistList
    }
    // 「全部」= 列表实际条数（含无标签），和 byLabel 各桶之和严格相等
    val totalCount = labelCounts.total
    // 忽略状态/标签、只看搜索词的匹配数：用来区分「搜索无结果」与「筛选后无结果」。
    val keywordMatchCount = remember(filterState.keyword, refreshVersion) {
        if (filterState.keyword.isBlank()) {
            totalCount
        } else {
            DownloadManager.downloadInfoList.count { filterState.matchesKeyword(it) }
        }
    }

    fun switchLabel(label: String?) {
        Settings.recentDownloadLabel.value = label
        filterState = filterState.copy(label = label)
        fabHidden = false
    }

    LaunchedEffect(filterState) {
        searchBarOffsetY = 0
    }

    ProvideSideSheetContent { drawerState ->
        fun closeSheet() = launch { drawerState.close() }
        TopAppBar(
            title = { Text(text = labelsStr) },
            windowInsets = WindowInsets(),
            colors = topBarOnDrawerColor(),
            actions = {
                // 多选态兜底：FAB 展开列在小屏/手势冲突下可能点不中，顶栏给一个固定的导出入口
                if (selectMode) {
                    IconButton(
                        onClick = {
                            val infoList = selectedInfos()
                            exitSelection("drawerTopBarExport")
                            com.hippo.ehviewer.util.AppLog.i("EXPORT_DIAG", "topbar export onClick got=${infoList.size}")
                            if (infoList.isNotEmpty()) {
                                launch {
                                    runCatching { exportSelected(infoList.toList()) }.onFailure {
                                        com.hippo.ehviewer.util.AppLog.e("EXPORT_DIAG", "topbar export threw", it)
                                    }
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = stringResource(com.ehviewer.core.i18n.R.string.export_as_archive),
                        )
                    }
                }
                if (DownloadsFilterMode.CUSTOM == filterMode) {
                    IconButton(
                        onClick = {
                            launch {
                                val text = awaitInputText(title = newLabel, hint = labelsStr) { text ->
                                    when {
                                        text.isBlank() -> raise(labelEmpty)
                                        text == defaultName -> raise(defaultInvalid)
                                        DownloadManager.containLabel(text) -> raise(labelExists)
                                    }
                                }
                                DownloadManager.addLabel(text)
                            }
                        },
                    ) {
                        Icon(imageVector = Icons.Default.NewLabel, contentDescription = null)
                    }
                    val letMeSelect = stringResource(R.string.let_me_select)
                    IconButton(
                        onClick = {
                            launch {
                                val selected = if (!Settings.hasDefaultDownloadLabel) {
                                    0
                                } else {
                                    DownloadManager.labelList.indexOfFirst { it.label == Settings.defaultDownloadLabel } + 2
                                }
                                awaitSelectAction(R.string.default_download_label, selected) {
                                    onSelect(letMeSelect) {
                                        Settings.hasDefaultDownloadLabel = false
                                    }
                                    onSelect(defaultName) {
                                        Settings.hasDefaultDownloadLabel = true
                                        Settings.defaultDownloadLabel = null
                                    }
                                    DownloadManager.labelList.forEach { (label) ->
                                        onSelect(label) {
                                            Settings.hasDefaultDownloadLabel = true
                                            Settings.defaultDownloadLabel = label
                                        }
                                    }
                                }()
                            }
                        },
                    ) {
                        Icon(imageVector = Icons.Default.Download, contentDescription = null)
                    }
                }
                val custom = stringResource(R.string.select_grouping_mode_custom)
                val artist = stringResource(R.string.select_grouping_mode_artist)
                IconButton(
                    onClick = {
                        launch {
                            awaitSelectAction(R.string.select_grouping_mode) {
                                val select = { mode: DownloadsFilterMode ->
                                    filterState = filterState.copy(mode = mode, label = "")
                                    Settings.downloadFilterMode.value = mode.flag
                                    Settings.recentDownloadLabel.value = ""
                                }
                                onSelect(custom) { select(DownloadsFilterMode.CUSTOM) }
                                onSelect(artist) { select(DownloadsFilterMode.ARTIST) }
                            }()
                        }
                    },
                ) {
                    Icon(imageVector = Icons.Default.Settings, contentDescription = null)
                }
            },
        )

        val dialogState by rememberUpdatedState(contextOf<DialogState>())
        val labelsListState = rememberLazyListState()
        val editEnable = DownloadsFilterMode.CUSTOM == filterMode
        val hapticFeedback = rememberHapticFeedback()
        val reorderableLabelState = rememberReorderableLazyListState(labelsListState) { from, to ->
            val fromPosition = from.index - 2
            val toPosition = to.index - 2
            DownloadManager.labelList.apply { add(toPosition, removeAt(fromPosition)) }
            hapticFeedback.performHapticFeedback(HapticFeedbackType.MOVE)
        }
        var fromIndex by remember { mutableIntStateOf(-1) }
        FastScrollLazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            state = labelsListState,
            contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Bottom).asPaddingValues(),
        ) {
            item {
                ListItem(
                    modifier = Modifier.clip(CardDefaults.shape).clickable {
                        switchLabel("")
                        closeSheet()
                    },
                    shadowElevation = 1.dp,
                    headlineContent = {
                        Text("$allName [$totalCount]")
                    },
                    colors = listItemOnDrawerColor(filterState.label == ""),
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clip(CardDefaults.shape).clickable {
                        switchLabel(null)
                        closeSheet()
                    },
                    shadowElevation = 1.dp,
                    headlineContent = {
                        Text("$emptyLabelName [${downloadsCount.getOrDefault(null, 0)}]")
                    },
                    colors = listItemOnDrawerColor(filterState.label == null),
                )
            }

            itemsIndexed(groupList, key = { _, (id) -> id }) { itemIndex, (id, label) ->
                val index by rememberUpdatedState(itemIndex)
                val item by rememberUpdatedState(label)
                ReorderableItem(
                    reorderableLabelState,
                    id,
                    enabled = editEnable,
                    animateItemModifier = Modifier.thenIf(animateItems) { animateItem() },
                ) { isDragging ->
                    // Not using rememberSwipeToDismissBoxState to prevent LazyColumn from reusing it
                    // SQLite may reuse ROWIDs from previously deleted rows so they'll have the same key
                    val dismissState = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold) }
                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {},
                        enableDismissFromStartToEnd = false,
                        gesturesEnabled = editEnable,
                        onDismiss = {
                            dialogState.runCatching {
                                awaitConfirmationOrCancel(confirmText = R.string.delete) {
                                    Text(text = stringResource(R.string.delete_label, item))
                                }
                            }.onSuccess {
                                DownloadManager.deleteLabel(item)
                                if (filterState.label == item) {
                                    switchLabel("")
                                }
                                refreshDownloads()
                            }.onFailure {
                                dismissState.reset()
                            }
                        },
                    ) {
                        val elevation by animateDpAsState(
                            if (isDragging) {
                                8.dp // md.sys.elevation.level4
                            } else {
                                1.dp // md.sys.elevation.level1
                            },
                            label = "elevation",
                        )
                        ListItem(
                            modifier = Modifier.clip(CardDefaults.shape).clickable {
                                switchLabel(item)
                                closeSheet()
                            },
                            shadowElevation = elevation,
                            headlineContent = {
                                val name = if (filterMode == DownloadsFilterMode.ARTIST) getTranslation(label) else label
                                Text("$name [${downloadsCount.getOrDefault(item, 0)}]")
                            },
                            trailingContent = editEnable.ifTrueThen {
                                Row {
                                    IconButton(
                                        onClick = {
                                            launch {
                                                val new = awaitInputText(initial = item, title = renameLabel, hint = labelsStr) { text ->
                                                    when {
                                                        text.isBlank() -> raise(labelEmpty)
                                                        text == defaultName -> raise(defaultInvalid)
                                                        DownloadManager.containLabel(text) -> raise(labelExists)
                                                    }
                                                }
                                                DownloadManager.renameLabel(item, new)
                                                if (filterState.label == item) {
                                                    switchLabel(new)
                                                }
                                                refreshDownloads()
                                            }
                                        },
                                    ) {
                                        Icon(imageVector = Icons.Default.Edit, contentDescription = null)
                                    }
                                    IconButton(
                                        onClick = {},
                                        modifier = Modifier.draggableHandle(
                                            onDragStarted = {
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.START)
                                                fromIndex = index
                                            },
                                            onDragStopped = {
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.END)
                                                if (fromIndex != -1) {
                                                    if (fromIndex != index) {
                                                        val range = if (fromIndex < index) fromIndex..index else index..fromIndex
                                                        val toUpdate = DownloadManager.labelList.slice(range)
                                                        toUpdate.zip(range).forEach { it.first.position = it.second }
                                                        launchIO { EhDB.updateDownloadLabel(toUpdate) }
                                                    }
                                                    fromIndex = -1
                                                }
                                            },
                                        ),
                                    ) {
                                        Icon(imageVector = Icons.Default.Reorder, contentDescription = null)
                                    }
                                }
                            },
                            colors = listItemOnDrawerColor(filterState.label == item),
                        )
                    }
                }
            }
        }
    }

    val searchFieldState = rememberTextFieldState()
    class DownloadLabelSuggestion(private val label: String) : Suggestion() {
        override val keyword = LABEL_PREFIX + label
        override fun onClick() {
            searchFieldState.setTextAndPlaceCursorAtEnd(keyword)
            searchBarExpanded = false
            switchLabel(label)
        }
    }
    fun setSearchBarExpanded(expanded: Boolean) {
        if (!expanded) {
            // OBS-310-01：收起搜索框时把输入框内容同步成已应用的搜索词（清空 → 清空搜索），
            // 这样列表、计数和搜索栏显示永远一致；提交路径（先 hide 后 onApplySearch）也仍成立。
            val input = normalizeSearchKeyword(searchFieldState.text.toString())
            if (input != filterState.keyword) {
                filterState = filterState.copy(keyword = input)
            }
        }
        searchBarExpanded = expanded
        fabHidden = expanded
        if (expanded) exitSelection("searchBarExpand")
    }
    val selectionLeadingIcon: (@Composable () -> Unit)? = if (selectMode) {
        {
            IconButton(onClick = { exitSelection("topBarExit") }) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.exit_selection),
                )
            }
        }
    } else {
        null
    }
    Box(modifier = Modifier.fillMaxSize()) {
        SearchBarScreen(
            onApplySearch = { filterState = filterState.copy(keyword = it) },
            expanded = searchBarExpanded,
            onExpandedChange = { setSearchBarExpanded(it) },
            // 多选态顶栏写「已选 N 本」，不再显示「下载 · 全部」——否则用户不知道自己在选什么
            title = if (selectMode) stringResource(R.string.downloads_selected_count, selection.count) else title,
            searchFieldHint = hint,
            searchFieldState = searchFieldState,
            collapsedLeadingIcon = selectionLeadingIcon,
            suggestionProvider = { query ->
                val label = query.substringAfter(LABEL_PREFIX, "")
                if (label.isEmpty()) {
                    emptyList()
                } else {
                    EhDB.searchDownloadLabel(label, 10).map(::DownloadLabelSuggestion)
                }
            },
            // 只在搜索词/标签/模式变化时展开顶栏；点状态 chip 只收窄列表，不把收起的搜索条弹回来。
            collapseResetKey = Triple(filterState.mode, filterState.label, filterState.keyword),
            searchBarOffsetY = { searchBarOffsetY },
            topStrip = {
                DownloadStatusFilterBar(
                    counts = statusCounts,
                    selected = filterState.status,
                    onSelected = { status ->
                        if (status != filterState.status) {
                            filterState = filterState.copy(status = status)
                            // 进入多选后切状态 = 退出多选，避免隐藏的选中项被误删。
                            exitSelection("statusFilter")
                        }
                    },
                )
            },
            trailingIcon = {
                val sideSheetState = LocalSideSheetState.current
                if (selectMode) {
                    val allSelected = allVisibleSelected(list.map { it.selectionKey }, selection)
                    TextButton(
                        onClick = {
                            if (allSelected) {
                                exitSelection("topBarDeselectAll")
                            } else {
                                selection = selection.selectAll(list.map { it.selectionKey })
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = stringResource(if (allSelected) R.string.deselect_all else R.string.select_all))
                    }
                } else {
                    var expanded by remember { mutableStateOf(false) }
                    IconButton(onClick = { gridView = !gridView }) {
                        val icon = if (gridView) Icons.AutoMirrored.Default.ViewList else Icons.Default.GridView
                        Icon(imageVector = icon, contentDescription = null)
                    }
                    IconButton(onClick = { expanded = !expanded }) {
                        Icon(imageVector = Icons.Default.MoreVert, contentDescription = null)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(
                            text = { Text(text = stringResource(id = R.string.download_labels)) },
                            onClick = {
                                expanded = false
                                launch { sideSheetState.open() }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(id = R.string.download_start_all)) },
                            onClick = {
                                expanded = false
                                DownloadService.startService(DownloadService.ACTION_START_ALL)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(id = R.string.download_stop_all)) },
                            onClick = {
                                expanded = false
                                launchIO { DownloadManager.stopAllDownload() }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(id = R.string.download_reset_reading_progress)) },
                            onClick = {
                                expanded = false
                                launchIO {
                                    awaitConfirmationOrCancel(
                                        confirmText = android.R.string.ok,
                                        dismissText = android.R.string.cancel,
                                    ) {
                                        Text(text = stringResource(id = R.string.reset_reading_progress_message))
                                    }
                                    withNonCancellableContext {
                                        DownloadManager.resetAllReadingProgress()
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(id = R.string.download_start_all_reversed)) },
                            onClick = {
                                expanded = false
                                val infoList = list.filter { it.state != DownloadInfo.STATE_FINISH }.asReversed()
                                DownloadService.startRangeDownload(infoList)
                            },
                        )
                    }
                }
            },
        ) { contentPadding ->
            val height by collectListThumbSizeAsState()
            // 多选底部工具栏（56dp + 1dp 分隔线）固定盖在底部；Scaffold 的 contentPadding 已含底部系统栏 inset，
            // 这里只补工具栏本体高度，避免最后一行被盖住或重复多留一份 inset。
            val extraBottom = if (selectMode) 57.dp else 0.dp
            val realPadding = contentPadding +
                PaddingValues(dimensionResource(id = com.hippo.ehviewer.R.dimen.gallery_list_margin_h), dimensionResource(id = com.hippo.ehviewer.R.dimen.gallery_list_margin_v)) +
                PaddingValues(bottom = extraBottom)
            val searchBarConnection = remember {
                val slop = ViewConfiguration.get(contextOf<Context>()).scaledTouchSlop
                val topPaddingPx = with(density) { contentPadding.calculateTopPadding().roundToPx() }
                object : NestedScrollConnection {
                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        val dy = -consumed.y
                        if (dy >= slop) {
                            fabHidden = true
                        } else if (dy <= -slop / 2) {
                            fabHidden = false
                        }
                        searchBarOffsetY = (searchBarOffsetY - dy).roundToInt().coerceIn(-topPaddingPx, 0)
                        return Offset.Zero // We never consume it
                    }
                }
            }

            fun onItemClick(info: DownloadInfo) {
                // #26：点卡片/封面统一：已完成（已下载）→ 续读；未完成/失败 → 进详情，不触发下载。
                if (canContinueReading(info)) {
                    launchIO { EhDB.putHistoryInfo(info) }
                    navToReader(info.galleryInfo)
                } else {
                    navToDetail(info.galleryInfo)
                }
            }

            Crossfade(targetState = gridView, label = "Downloads") { showGridView ->
                if (showGridView) {
                    val gridInterval = dimensionResource(com.hippo.ehviewer.R.dimen.gallery_grid_interval)
                    val thumbColumns by Settings.thumbColumns.collectAsState()
                    FastScrollLazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(thumbColumns),
                        modifier = Modifier.nestedScroll(searchBarConnection).fillMaxSize(),
                        contentPadding = realPadding,
                        verticalItemSpacing = gridInterval,
                        horizontalArrangement = Arrangement.spacedBy(gridInterval),
                    ) {
                        items(list, key = { it.selectionKey }) { info ->
                            // 网格视图原来长按直接进详情，批量操作在这套布局下完全没有入口。
                            // 现在长按 = 进选择态（和列表视图一致），选中态有勾选遮罩
                            Box(modifier = Modifier.thenIf(animateItems) { animateItem() }) {
                                GalleryInfoGridItem(
                                    onClick = {
                                        if (selectMode) {
                                            toggleItem(info, "tap", "grid")
                                        } else {
                                            onItemClick(info)
                                        }
                                    },
                                    onLongClick = {
                                        if (selectMode) {
                                            toggleItem(info, "longPress", "grid")
                                        } else {
                                            selectItem(info, "longPress", "grid")
                                        }
                                    },
                                    info = info,
                                    showLanguage = false,
                                    showProgress = showProgress,
                                    cornerAction = if (selectMode) {
                                        null
                                    } else {
                                        {
                                            DownloadItemActions(
                                                info = info,
                                                onViewDetail = { navToDetail(info.galleryInfo) },
                                                onContinueReading = {
                                                    launchIO { EhDB.putHistoryInfo(info) }
                                                    navToReader(info.galleryInfo)
                                                },
                                                onOpenChapter = { chapterId ->
                                                    launchIO { EhDB.putHistoryInfo(info) }
                                                    navToReaderChapter(info, chapterId)
                                                },
                                                onRedownload = { redownloadTarget = info },
                                                onExport = { launch { runCatching { exportSelected(listOf(info)) } } },
                                                onMoveLabel = {
                                                    launch {
                                                        showMoveDownloadLabelList(listOf(info))
                                                        refreshDownloads()
                                                    }
                                                },
                                                onDelete = { deleteTargets = listOf(info) },
                                                onCover = true,
                                            )
                                        }
                                    },
                                )
                                if (selection.contains(info.selectionKey)) {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    )
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "已选中",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    FastScrollLazyColumn(
                        modifier = Modifier.nestedScroll(searchBarConnection).fillMaxSize(),
                        contentPadding = realPadding,
                        verticalArrangement = Arrangement.spacedBy(dimensionResource(com.hippo.ehviewer.R.dimen.gallery_list_interval)),
                    ) {
                        items(list, key = { it.selectionKey }) { info ->
                            val checked = selection.contains(info.selectionKey)
                            CheckableItem(
                                checked = checked,
                                modifier = Modifier.thenIf(animateItems) { animateItem() },
                            ) { interactionSource ->
                                DownloadCard(
                                    onClick = {
                                        if (selectMode) {
                                            toggleItem(info, "tap", "list")
                                        } else {
                                            onItemClick(info)
                                        }
                                    },
                                    onThumbClick = {
                                        // 选择态里点缩略图也是切换选中：否则「点了没反应」会被当成又一个死入口
                                        if (selectMode) {
                                            toggleItem(info, "thumb", "list")
                                        } else {
                                            onItemClick(info)
                                        }
                                    },
                                    onLongClick = {
                                        // 选择态里长按等价于点一下：不能出现「长按明明按在卡上却什么都不变」
                                        if (selectMode) {
                                            toggleItem(info, "longPress", "list")
                                        } else {
                                            selectItem(info, "longPress", "list")
                                        }
                                    },
                                    onStart = {
                                        DownloadService.startDownload(info.galleryInfo)
                                    },
                                    onStop = { launchIO { DownloadManager.stopDownload(info.site, info.gid) } },
                                    info = info,
                                    selectMode = selectMode,
                                    showProgress = showProgress,
                                    onOpenChapter = { chapterId ->
                                        // 多话本：章节表里点一话 → 直接进那一话第 1 页
                                        launchIO { EhDB.putHistoryInfo(info) }
                                        navToReaderChapter(info, chapterId)
                                    },
                                    trailingMenu = if (selectMode) {
                                        null
                                    } else {
                                        {
                                            DownloadItemActions(
                                                info = info,
                                                onViewDetail = { navToDetail(info.galleryInfo) },
                                                onContinueReading = {
                                                    launchIO { EhDB.putHistoryInfo(info) }
                                                    navToReader(info.galleryInfo)
                                                },
                                                onOpenChapter = { chapterId ->
                                                    launchIO { EhDB.putHistoryInfo(info) }
                                                    navToReaderChapter(info, chapterId)
                                                },
                                                onRedownload = { redownloadTarget = info },
                                                onExport = { launch { runCatching { exportSelected(listOf(info)) } } },
                                                onMoveLabel = {
                                                    launch {
                                                        showMoveDownloadLabelList(listOf(info))
                                                        refreshDownloads()
                                                    }
                                                },
                                                onDelete = { deleteTargets = listOf(info) },
                                                onCover = false,
                                            )
                                        }
                                    },
                                    modifier = Modifier.height(height),
                                    interactionSource = interactionSource,
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularWavyProgressIndicator()
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(id = R.string.downloads_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (list.isEmpty()) {
                val emptyKind = filterState.emptyKind(totalCount, keywordMatchCount, list.size)
                Column(
                    modifier = Modifier
                        .padding(realPadding)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = EhIcons.Big.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.padding(16.dp).size(64.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    when (emptyKind) {
                        DownloadsEmptyKind.NoDownloads -> {
                            Text(
                                text = stringResource(id = R.string.no_download_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(id = R.string.no_download_info),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(16.dp))
                            TextButton(
                                onClick = {
                                    navigator.navigate(SourcePagerScreenDestination) {
                                        popUpTo(DownloadsScreenDestination) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(text = stringResource(id = R.string.no_download_action_home))
                            }
                        }
                        DownloadsEmptyKind.SearchMiss -> {
                            Text(
                                text = stringResource(id = R.string.downloads_empty_search_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(Modifier.height(16.dp))
                            TextButton(
                                onClick = {
                                    searchFieldState.clearText()
                                    setSearchBarExpanded(false)
                                    filterState = filterState.copy(keyword = "")
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(text = stringResource(id = R.string.downloads_empty_search_clear))
                            }
                        }
                        DownloadsEmptyKind.FilterMiss -> {
                            Text(
                                text = stringResource(id = R.string.downloads_empty_filter_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(Modifier.height(16.dp))
                            TextButton(
                                onClick = {
                                    Settings.recentDownloadLabel.value = ""
                                    filterState = filterState.copy(label = "", status = DownloadStatusFilter.ALL)
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(text = stringResource(id = R.string.downloads_empty_filter_clear))
                            }
                        }
                        DownloadsEmptyKind.None -> Unit
                    }
                }
            }
        }
        // 多选操作只在底部工具栏：开始 / 暂停 / 导出 / 移动 / 删除
        if (selectMode) {
            val selected = selectedInfos()
            val startable = startableDownloads(selected)
            val pausable = pausableDownloads(selected)
            DownloadSelectionBottomBar(
                startableCount = startable.size,
                pausableCount = pausable.size,
                selectedCount = selected.size,
                onStart = {
                    if (startable.isNotEmpty()) {
                        DownloadService.startRangeDownload(startable)
                        val message = exportContext.getString(R.string.downloads_started_count, startable.size)
                        launch { snackbarHostState.showSnackbar(message) }
                    }
                },
                onPause = {
                    if (pausable.isNotEmpty()) {
                        val message = exportContext.getString(R.string.downloads_paused_count, pausable.size)
                        launchIO {
                            DownloadManager.stopRangeDownload(pausable)
                            withUIContext { snackbarHostState.showSnackbar(message) }
                        }
                    }
                },
                onExport = {
                    val infoList = selected
                    exitSelection("toolbarExport")
                    if (infoList.isNotEmpty()) {
                        launch { runCatching { exportSelected(infoList.toList()) } }
                    }
                },
                onMove = {
                    val infoList = selected
                    exitSelection("toolbarMove")
                    launch {
                        showMoveDownloadLabelList(infoList)
                        refreshDownloads()
                    }
                },
                onDelete = { if (selected.isNotEmpty()) deleteTargets = selected },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    val hideFab by asyncState(
        produce = { fabHidden },
        transform = {
            onEachLatest { hide ->
                if (!hide) delay(FAB_ANIMATE_TIME.toLong())
            }
        },
    )

    LaunchedEffect(selectMode) {
        if (selectMode) fabExpanded = false
    }

    // 选择态隐藏右下 FAB/菜单，操作只在顶栏与底部工具栏，不双入口。
    FabLayout(
        hidden = hideFab || selectMode,
        expanded = fabExpanded && !selectMode,
        onExpandChanged = { fabExpanded = it },
        autoCancel = true,
    ) {
        onClick(Icons.Default.Shuffle) {
            if (list.isNotEmpty()) {
                withUIContext { navToReader(list.random().galleryInfo) }
            }
        }
        onClick(Icons.AutoMirrored.Default.Sort) {
            val oldMode = SortMode.from(sortMode)
            val sortModes = contextOf<Context>().resources.getStringArray(com.hippo.ehviewer.R.array.download_sort_modes).toList()
            val (selected, checked) = awaitSelectItemWithCheckBox(
                sortModes,
                R.string.sort_by,
                R.string.group_by_download_label,
                SortMode.All.indexOfFirst { it.field == oldMode.field && it.order == oldMode.order },
                oldMode.groupByDownloadLabel,
            )
            val mode = SortMode.All[selected].copy(groupByDownloadLabel = checked)
            if (mode != oldMode) {
                sortMode = mode.flag
                isLoading = true
                DownloadManager.sortDownloads(mode)
                refreshDownloads()
            }
        }
    }

    deleteTargets?.let { targets ->
        DownloadDeleteDialog(
            infos = targets,
            onDismiss = { deleteTargets = null },
            onConfirm = { deleteFiles, clearProgress -> performDelete(targets, deleteFiles, clearProgress) },
        )
    }
    redownloadTarget?.let { target ->
        DownloadRedownloadDialog(
            info = target,
            onDismiss = { redownloadTarget = null },
            onConfirm = {
                redownloadTarget = null
                launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            DownloadManager.deleteDownload(target.site, target.gid, deleteFiles = true)
                        }
                        withUIContext { DownloadService.startDownload(target.galleryInfo) }
                    }.onFailure {
                        com.hippo.ehviewer.util.AppLog.e("Downloads", "redownload ${target.site}:${target.gid} failed", it)
                    }
                }
            },
        )
    }
}

private const val LABEL_PREFIX = "label:"

/** 刷新版本号单调递增：同一帧内多次刷新也得到不同值，不会像布尔取反那样相互抵消。 */
internal fun nextDownloadRefreshVersion(current: Int): Int = current + 1
