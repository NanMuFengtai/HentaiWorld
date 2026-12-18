package com.hippo.ehviewer.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hippo.ehviewer.ui.common.CardReadProgress
import com.hippo.ehviewer.ui.common.CardReadState
import com.hippo.ehviewer.ui.common.CardStatusBadge
import com.hippo.ehviewer.ui.common.cardStatusBadges

/** 封面右上角状态角标：16dp 内图 + 深色半透明底，最多两个（↓、✓）。 */
@Composable
fun CardStatusBadges(
    downloaded: Boolean,
    readState: CardReadState,
    modifier: Modifier = Modifier,
) {
    val badges = cardStatusBadges(downloaded, readState)
    if (badges.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badges.forEach { badge ->
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when (badge) {
                        CardStatusBadge.Downloaded -> Icons.Default.Download
                        CardStatusBadge.FinishedRead -> Icons.Default.Check
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** 封面底部 2dp 细进度条；仅在 0 < 进度 < 完读时显示。 */
@Composable
fun CardReadProgressBar(
    progress: CardReadProgress,
    modifier: Modifier = Modifier,
) {
    if (progress.state != CardReadState.Partial) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(Color.Black.copy(alpha = 0.35f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.fraction)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}
