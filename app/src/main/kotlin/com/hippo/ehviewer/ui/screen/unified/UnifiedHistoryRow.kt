package com.hippo.ehviewer.ui.screen.unified

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R
import com.ehviewer.core.source.SourceImage
import com.hippo.ehviewer.history.HistoryReadingAction
import com.hippo.ehviewer.history.UnifiedHistoryEntry
import com.hippo.ehviewer.history.historyProgressInfo
import com.hippo.ehviewer.history.historyReadingAction
import com.hippo.ehviewer.ui.common.sourceNameRes
import com.hippo.ehviewer.ui.main.SiteAccent

/**
 * 统一历史行：封面 + 标题 + 来源/时间 + 有进度时的续读条与「继续阅读」。
 *
 * 行主体点击仍进对应源详情；「继续阅读」是行内独立按钮，直接按进度进阅读器。
 */
@Composable
fun UnifiedHistoryRow(
    entry: UnifiedHistoryEntry,
    coverUrl: String?,
    coverImage: SourceImage?,
    timeText: String,
    onClick: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = historyProgressInfo(entry)
    val readingAction = historyReadingAction(entry)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnifiedCover(
            coverUrl = coverUrl,
            coverImage = coverImage,
            modifier = Modifier.width(56.dp).height(76.dp),
        )
        Column(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(SiteAccent.of(entry.siteIndex)),
                )
                val sourceName = stringResource(sourceNameRes(entry.siteIndex))
                Text(
                    text = if (timeText.isBlank()) sourceName else "$sourceName · $timeText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (progress != null) {
                val progressLabel = when {
                    progress.finished -> stringResource(R.string.progress_reread)
                    progress.chapterNumber != null -> stringResource(
                        R.string.history_chapter_progress,
                        progress.chapterNumber,
                        progress.currentPage,
                        progress.totalPages,
                    )
                    else -> stringResource(R.string.progress_resume, progress.currentPage, progress.totalPages)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LinearProgressIndicator(
                        progress = { progress.currentPage.toFloat() / progress.totalPages },
                        modifier = Modifier.width(44.dp).height(3.dp),
                        strokeCap = StrokeCap.Round,
                    )
                    Text(
                        text = progressLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (readingAction != HistoryReadingAction.NONE) {
            TextButton(
                onClick = onContinue,
                modifier = Modifier.heightIn(min = 48.dp).padding(start = 4.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = stringResource(
                        when (readingAction) {
                            HistoryReadingAction.REREAD -> R.string.progress_reread
                            else -> R.string.history_continue_reading
                        },
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}
