package com.hippo.ehviewer.ui.screen.unified

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ehviewer.core.database.model.GalleryEntity
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.client.keyToUrl
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.favorites.FavoriteRemoval
import com.hippo.ehviewer.favorites.FavoriteSync
import com.hippo.ehviewer.nhentai.NhentaiCdn
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.ErrorNotice
import com.hippo.ehviewer.ui.common.PageErrorNotice
import com.hippo.ehviewer.ui.common.SourceFilterChips
import com.hippo.ehviewer.ui.common.pagesMetaText
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 合并收藏：六个源在本机的收藏合成一张列表。
 *
 * 数据是**本地镜像**（`LOCAL_FAVORITES`）：详情页点收藏会双写（站内 + 本地），
 * 所以这里列出来的就是「我收藏过的」，即使某个站的账号掉了也还在。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.UnifiedFavoritesScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    DrawerHandle(true)
    val context = LocalContext.current
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var entries by remember { mutableStateOf<List<GalleryEntity>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var pendingRemove by remember { mutableStateOf<GalleryEntity?>(null) }
    var removing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = LocalSnackBarHostState.current

    /** 重新按当前筛选拉一遍本地镜像（同步后、取消收藏后都用它，别各写一份过滤逻辑）。 */
    suspend fun refreshEntries() {
        try {
            val all = EhDB.localFavoritesAll()
            entries = if (selected.isEmpty()) {
                all
            } else {
                val keys = selected.map { Sites.keyOf(it) }.toSet()
                all.filter { it.site in keys }
            }
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: context.getString(
                com.ehviewer.core.i18n.R.string.unified_favorites_load_failed,
            )
        }
    }

    /** 错误区「重试」：只重读本地镜像，不走站内同步（syncNow）。 */
    fun retryLocalEntries() {
        if (loading) return
        loading = true
        scope.launch {
            try {
                refreshEntries()
            } finally {
                loading = false
            }
        }
    }

    // 同步站内收藏 → 本地镜像：老账号的收藏在服务器上，不拉一遍合并页就是空的
    fun syncNow() {
        if (syncing) return
        syncing = true
        syncMessage = null
        scope.launch {
            try {
                try {
                    val r = FavoriteSync.syncAll()
                    syncMessage = when {
                        r.failedSources.isNotEmpty() -> context.getString(
                            com.ehviewer.core.i18n.R.string.unified_favorites_sync_partial,
                            r.imported,
                            r.failedSources.joinToString("/"),
                        )
                        r.imported == 0 -> context.getString(
                            com.ehviewer.core.i18n.R.string.unified_favorites_sync_none,
                        )
                        else -> context.getString(
                            com.ehviewer.core.i18n.R.string.unified_favorites_sync_success,
                            r.imported,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    syncMessage = context.getString(
                        com.ehviewer.core.i18n.R.string.unified_favorites_sync_failed,
                        e.message,
                    )
                }
                // 同步完重新读一遍本地镜像；失败时也重读，保留已有条目
                refreshEntries()
            } finally {
                syncing = false
            }
        }
    }

    fun submitRemove(target: GalleryEntity, mode: UnifiedFavoriteRemoveMode) {
        if (removing) return
        removing = true
        scope.launch {
            val displayTitle = target.title?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.unified_favorites_untitled)
            try {
                val result = when (mode) {
                    UnifiedFavoriteRemoveMode.LocalOnly -> FavoriteRemoval.removeLocalOnly(target.site, target.gid)
                    UnifiedFavoriteRemoveMode.LocalAndRemote -> FavoriteRemoval.removeWithRemote(
                        site = target.site,
                        gid = target.gid,
                        extra = unifiedFavoriteRemoteExtra(target.gidText, target.token),
                    )
                }
                val decision = unifiedFavoriteRemoveDecision(displayTitle, result)
                if (decision.refresh) {
                    refreshEntries()
                }
                syncMessage = if (decision.messageArgs.isEmpty()) {
                    context.getString(decision.messageRes)
                } else {
                    context.getString(decision.messageRes, *decision.messageArgs.toTypedArray())
                }
                if (result is FavoriteRemoval.Result.Failed) {
                    com.hippo.ehviewer.util.AppLog.w(
                        "UnifiedFavorites",
                        "remove failed site=${target.site} gid=${target.gid} kind=${result.kind} remoteCanceled=${result.remoteCanceled}",
                        result.cause,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.hippo.ehviewer.util.AppLog.w(
                    "UnifiedFavorites",
                    "remove crashed site=${target.site} gid=${target.gid}",
                    e,
                )
                refreshEntries()
                syncMessage = context.getString(
                    R.string.unified_favorites_remove_failed,
                    e.message ?: e.javaClass.simpleName,
                )
            } finally {
                removing = false
                pendingRemove = null
            }
        }
    }

    LaunchedEffect(selected) {
        loading = true
        error = null
        try {
            val all = EhDB.localFavoritesAll()
            entries = if (selected.isEmpty()) {
                all
            } else {
                val keys = selected.map { Sites.keyOf(it) }.toSet()
                all.filter { it.site in keys }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: context.getString(
                com.ehviewer.core.i18n.R.string.unified_favorites_load_failed,
            )
        }
        loading = false
    }

    pendingRemove?.let { target ->
        UnifiedFavoriteRemoveDialog(
            target = target,
            removing = removing,
            onDismiss = { if (!removing) pendingRemove = null },
            onLocalOnly = { submitRemove(target, UnifiedFavoriteRemoveMode.LocalOnly) },
            onRemote = { submitRemove(target, UnifiedFavoriteRemoveMode.LocalAndRemote) },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = com.ehviewer.core.i18n.R.string.all_favourites)) },
                navigationIcon = { NavigationIcon() },
                actions = {
                    if (syncing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = ::syncNow) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(
                                    com.ehviewer.core.i18n.R.string.unified_favorites_sync_a11y,
                                ),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            SourceFilterChips(
                selected = selected,
                onToggle = { site ->
                    selected = if (site in selected) selected - site else selected + site
                },
                onClear = { selected = emptySet() },
                allLabel = stringResource(id = com.ehviewer.core.i18n.R.string.history_all_sources),
            )
            if (entries.isNotEmpty()) {
                syncMessage?.let {
                    Text(
                        text = it,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    error != null -> PageErrorNotice(
                        raw = error,
                        onRetry = ::retryLocalEntries,
                        onBack = { navigator.popBackStack() },
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    entries.isEmpty() -> Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(
                                com.ehviewer.core.i18n.R.string.unified_favorites_empty_hint,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = ::syncNow, enabled = !syncing) {
                            Text(
                                if (syncing) {
                                    stringResource(com.ehviewer.core.i18n.R.string.unified_favorites_syncing)
                                } else {
                                    stringResource(com.ehviewer.core.i18n.R.string.unified_favorites_sync)
                                },
                            )
                        }
                        syncMessage?.let {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(entries, key = { "${it.site}:${it.gid}" }) { entity ->
                            val site = Sites.indexOf(entity.site)
                            val pagesUnit = stringResource(com.ehviewer.core.i18n.R.string.unit_pages)
                            val chaptersUnit = stringResource(com.ehviewer.core.i18n.R.string.unit_chapters)
                            UnifiedRow(
                                site = site,
                                title = entity.title ?: stringResource(
                                    com.ehviewer.core.i18n.R.string.unified_favorites_untitled,
                                ),
                                subtitle = pagesMetaText(entity.pages, null, pagesUnit, chaptersUnit)
                                    ?: stringResource(com.ehviewer.core.i18n.R.string.detail_favorited),
                                coverUrl = when (Sites.indexOf(entity.site)) {
                                    Sites.NHENTAI -> entity.thumbKey?.takeIf { it.isNotBlank() }?.let(NhentaiCdn::thumb)
                                    Sites.EH -> entity.thumbKey?.takeIf { it.isNotBlank() }?.let(::keyToUrl)
                                    else -> null
                                },
                                onLongClick = { pendingRemove = entity },
                                onClick = {
                                    if (!navigator.openUnifiedDetail(
                                            site = site,
                                            galleryId = entity.gidText ?: entity.token.takeIf { it.isNotBlank() }
                                                ?: entity.gid.toString(),
                                            gid = entity.gid,
                                            token = entity.token.takeIf { it.isNotBlank() },
                                        )
                                    ) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(
                                                    com.ehviewer.core.i18n.R.string.unified_favorites_missing_token,
                                                ),
                                            )
                                        }
                                    }
                                },
                            )
                            UnifiedRowDivider()
                        }
                    }
                }
            }
        }
    }
}

/**
 * 统一收藏取消确认弹窗。
 *
 * 安全默认是主按钮「仅移除本地」（进弹窗后默认焦点在它）；只有 nhentai / 禁漫 / 哔咔
 * 才在正文中间给出 error 色的次选项「同时取消…站内账号收藏」。保留按钮只关闭、不执行。
 */
@Composable
private fun UnifiedFavoriteRemoveDialog(
    target: GalleryEntity,
    removing: Boolean,
    onDismiss: () -> Unit,
    onLocalOnly: () -> Unit,
    onRemote: () -> Unit,
) {
    val plan = remember(target.site) { unifiedFavoriteRemoveDialogPlan(target.site) }
    val title = target.title?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.unified_favorites_untitled)
    AlertDialog(
        onDismissRequest = { if (!removing) onDismiss() },
        title = { Text(text = stringResource(R.string.unified_favorites_remove_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = stringResource(plan.localOnlyExplanationRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                plan.remoteOption?.let { remote ->
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = onRemote,
                        enabled = !removing,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = stringResource(remote.actionRes, stringResource(remote.sourceNameRes)))
                    }
                    Text(
                        text = stringResource(remote.descriptionRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            // 请求焦点必须发生在弹窗自己的 Dialog 组合里：放在调用方组合的 LaunchedEffect
            // 只等到一帧，无法保证 confirmButton 的 FocusRequester 已经挂载。
            val safeFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                safeFocusRequester.requestFocus()
            }
            Button(
                onClick = onLocalOnly,
                enabled = !removing,
                modifier = Modifier.focusRequester(safeFocusRequester).heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(plan.localOnlyActionRes))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !removing,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(R.string.unified_favorites_remove_keep))
            }
        },
    )
}
