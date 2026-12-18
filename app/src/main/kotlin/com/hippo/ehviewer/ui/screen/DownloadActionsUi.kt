package com.hippo.ehviewer.ui.screen

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.client.EhUtils
import com.hippo.ehviewer.download.source.DownloadChapterSummary
import com.hippo.ehviewer.download.source.DownloadChapters
import com.hippo.ehviewer.ui.main.DownloadChaptersDialog
import com.hippo.ehviewer.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 单张下载卡片右侧/封面右上的「更多」入口，列表与网格共用同一份菜单。 */
@Composable
fun DownloadItemActions(
    info: DownloadInfo,
    onViewDetail: () -> Unit,
    onContinueReading: () -> Unit,
    onOpenChapter: (String) -> Unit,
    onRedownload: () -> Unit,
    onExport: () -> Unit,
    onMoveLabel: () -> Unit,
    onDelete: () -> Unit,
    onCover: Boolean = false,
) {
    var expanded by remember(info.site, info.gid) { mutableStateOf(false) }
    var chapterSummary by remember(info.site, info.gid, info.state) { mutableStateOf<DownloadChapterSummary?>(null) }
    var chapterLoaded by remember(info.site, info.gid, info.state) { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded && !chapterLoaded) {
            chapterSummary = runCatching { DownloadChapters.of(info) }.getOrNull()
            chapterLoaded = true
        }
    }
    val moreLabel = stringResource(R.string.more)
    Box {
        if (onCover) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = { expanded = true }),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = moreLabel,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        } else {
            IconButton(onClick = { expanded = true }, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = moreLabel,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            downloadItemActions(info, hasChapters = chapterSummary != null).forEach { action ->
                val labelRes = when (action) {
                    DownloadItemAction.ViewDetail -> R.string.download_view_detail
                    DownloadItemAction.ContinueReading -> R.string.download_continue_reading
                    DownloadItemAction.Chapters -> R.string.download_chapter_list
                    DownloadItemAction.Redownload -> R.string.download_redownload
                    DownloadItemAction.ExportCbz -> R.string.download_export_cbz
                    DownloadItemAction.MoveLabel -> R.string.download_move_label
                    DownloadItemAction.Delete -> R.string.delete
                }
                DropdownMenuItem(
                    text = { Text(text = stringResource(labelRes)) },
                    onClick = {
                        expanded = false
                        when (action) {
                            DownloadItemAction.ViewDetail -> onViewDetail()
                            DownloadItemAction.ContinueReading -> onContinueReading()
                            DownloadItemAction.Chapters -> showChapters = true
                            DownloadItemAction.Redownload -> onRedownload()
                            DownloadItemAction.ExportCbz -> onExport()
                            DownloadItemAction.MoveLabel -> onMoveLabel()
                            DownloadItemAction.Delete -> onDelete()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
    if (showChapters) {
        chapterSummary?.let { summary ->
            DownloadChaptersDialog(
                summary = summary,
                onDismiss = { showChapters = false },
                onOpenChapter = onOpenChapter,
            )
        }
    }
}

/** 多选态底部固定工具栏：开始 / 暂停 / 导出 / 移动 / 删除。 */
@Composable
fun DownloadSelectionBottomBar(
    startableCount: Int,
    pausableCount: Int,
    selectedCount: Int,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onExport: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom)),
        ) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SelectionBarItem(
                    icon = Icons.Default.PlayArrow,
                    labelRes = R.string.downloads_action_start,
                    enabled = startableCount > 0,
                    onClick = onStart,
                )
                SelectionBarItem(
                    icon = Icons.Default.Pause,
                    labelRes = R.string.downloads_action_pause,
                    enabled = pausableCount > 0,
                    onClick = onPause,
                )
                SelectionBarItem(
                    icon = Icons.Default.Save,
                    labelRes = R.string.downloads_action_export,
                    enabled = selectedCount > 0,
                    onClick = onExport,
                )
                SelectionBarItem(
                    icon = Icons.AutoMirrored.Default.DriveFileMove,
                    labelRes = R.string.downloads_action_move,
                    enabled = selectedCount > 0,
                    onClick = onMove,
                )
                SelectionBarItem(
                    icon = Icons.Default.Delete,
                    labelRes = R.string.delete,
                    enabled = selectedCount > 0,
                    danger = true,
                    onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun RowScope.SelectionBarItem(
    icon: ImageVector,
    @StringRes labelRes: Int,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = when {
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(labelRes),
            color = tint,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** #27 删除确认弹窗：多选与 #26 单本删除共用。 */
@Composable
fun DownloadDeleteDialog(
    infos: List<DownloadInfo>,
    onDismiss: () -> Unit,
    onConfirm: (deleteFiles: Boolean, clearProgress: Boolean) -> Unit,
) {
    if (infos.isEmpty()) return
    val context = LocalContext.current
    var deleteFiles by remember(infos) { mutableStateOf(true) }
    var clearProgress by remember(infos) { mutableStateOf(false) }
    var releaseBytes by remember(infos) { mutableStateOf<Long?>(null) }
    LaunchedEffect(infos) {
        releaseBytes = withContext(Dispatchers.IO) { estimateReleaseBytes(infos) }
    }
    val count = infos.size
    val title = if (count == 1) {
        context.getString(R.string.downloads_delete_title_single, EhUtils.getSuitableTitle(infos.first()))
    } else {
        context.getString(R.string.downloads_delete_title_multi, count)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.downloads_delete_message, count),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (hasActiveDownloads(infos)) {
                    Text(
                        text = stringResource(R.string.downloads_delete_active_note),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                releaseBytes?.let { bytes ->
                    if (bytes > 0L) {
                        Text(
                            text = stringResource(
                                R.string.downloads_delete_release_estimate,
                                FileUtils.humanReadableByteCount(bytes),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                DeleteCheckRow(
                    checked = deleteFiles,
                    onCheckedChange = { deleteFiles = it },
                    label = stringResource(R.string.downloads_delete_local_files),
                    description = stringResource(R.string.downloads_delete_local_files_desc),
                )
                DeleteCheckRow(
                    checked = clearProgress,
                    onCheckedChange = { clearProgress = it },
                    label = stringResource(R.string.downloads_delete_clear_progress),
                    description = stringResource(R.string.downloads_delete_clear_progress_desc),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(deleteFiles, clearProgress) },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(text = stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun DeleteCheckRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Column(modifier = Modifier.padding(top = 2.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** #26 重新下载确认：说明会清掉已下载页面；有页数/大小时写入说明，未知就不写。 */
@Composable
fun DownloadRedownloadDialog(
    info: DownloadInfo,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val context = LocalContext.current
    var releaseBytes by remember(info.site, info.gid) { mutableStateOf<Long?>(null) }
    LaunchedEffect(info.site, info.gid) {
        releaseBytes = withContext(Dispatchers.IO) { estimateReleaseBytes(listOf(info)) }
    }
    val pages = info.pages.takeIf { it > 0 }
    val sizeText = releaseBytes?.takeIf { it > 0L }?.let { FileUtils.humanReadableByteCount(it) }
    val message = when {
        pages != null && sizeText != null -> context.getString(R.string.download_redownload_message_pages_size, pages, sizeText)
        pages != null -> context.getString(R.string.download_redownload_message_pages, pages)
        else -> context.getString(R.string.download_redownload_message)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.download_redownload_title, EhUtils.getSuitableTitle(info))) },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(R.string.download_redownload))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}
