package com.hippo.ehviewer.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R

/**
 * 下载页搜索栏下方的状态筛选条：全部 / 下载中 / 等待中 / 已暂停 / 失败 / 已完成。
 *
 * 视觉高 32dp（FilterChip），M3 自带 48dp 点击区；整条高 48dp，横滑。
 * 计数为 0 也显示，顺序固定不隐藏。
 */
@Composable
fun DownloadStatusFilterBar(
    counts: DownloadStatusCounts,
    selected: DownloadStatusFilter,
    onSelected: (DownloadStatusFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth().height(48.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(DownloadStatusFilter.entries, key = { it.name }) { status ->
            val isSelected = status == selected
            val label = stringResource(status.labelRes)
            val count = counts.count(status)
            FilterChip(
                selected = isSelected,
                onClick = { onSelected(status) },
                label = {
                    Text(
                        text = stringResource(R.string.download_chip_count, label, count),
                        maxLines = 1,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

private val DownloadStatusFilter.labelRes: Int
    get() = when (this) {
        DownloadStatusFilter.ALL -> R.string.download_chip_all
        DownloadStatusFilter.DOWNLOADING -> R.string.download_chip_downloading
        DownloadStatusFilter.WAITING -> R.string.download_chip_waiting
        DownloadStatusFilter.PAUSED -> R.string.download_chip_paused
        DownloadStatusFilter.FAILED -> R.string.download_chip_failed
        DownloadStatusFilter.FINISHED -> R.string.download_chip_finished
    }
