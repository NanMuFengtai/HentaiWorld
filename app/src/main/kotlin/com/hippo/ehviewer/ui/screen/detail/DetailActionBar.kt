package com.hippo.ehviewer.ui.screen.detail

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.i18n.R

/** 下载按钮的展示状态：文案资源、是否可点、是否显示进度圈。 */
data class DetailDownloadUi(
    @StringRes val labelRes: Int,
    val enabled: Boolean,
    val loading: Boolean = false,
)

/**
 * 统一五态下载映射（E / hitomi / 绅士漫画共用）。
 *
 * 已暂停（STATE_NONE 但有记录）点击继续；下载中/等待中禁用并转圈；已下载禁用；
 * 失败显示重试可点；没有记录（STATE_INVALID）显示下载。
 */
fun detailDownloadUi(state: Int, archiving: Boolean = false): DetailDownloadUi = when (state) {
    DownloadInfo.STATE_INVALID -> DetailDownloadUi(R.string.download, enabled = true)
    DownloadInfo.STATE_NONE -> DetailDownloadUi(R.string.download_state_paused, enabled = true)
    DownloadInfo.STATE_WAIT, DownloadInfo.STATE_DOWNLOAD -> DetailDownloadUi(
        labelRes = if (archiving) R.string.download_state_archiving else R.string.download_state_downloading,
        enabled = false,
        loading = true,
    )
    DownloadInfo.STATE_FINISH -> DetailDownloadUi(R.string.download_state_downloaded, enabled = false)
    DownloadInfo.STATE_FAILED -> DetailDownloadUi(R.string.action_retry, enabled = true)
    else -> DetailDownloadUi(R.string.download, enabled = true)
}

/**
 * 三按钮操作行：下载 1 : 收藏 1 : 阅读 2，阅读在右手边、实心主按钮。
 * 文案全部走资源，数字不截断；只有阅读允许省略号。
 */
@Composable
fun DetailActionBar(
    download: DetailDownloadUi,
    favorite: Boolean?,
    readLabel: String,
    readEnabled: Boolean = true,
    onDownload: () -> Unit,
    onFavorite: () -> Unit,
    onRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val buttonPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onDownload,
            enabled = download.enabled,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            contentPadding = buttonPadding,
        ) {
            if (download.loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = stringResource(download.labelRes),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (favorite != null) {
            OutlinedButton(
                onClick = onFavorite,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = buttonPadding,
            ) {
                Icon(
                    imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(if (favorite) R.string.detail_favorited else R.string.favourite),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Button(
            onClick = onRead,
            enabled = readEnabled,
            modifier = Modifier.weight(2f).heightIn(min = 48.dp),
            contentPadding = buttonPadding,
        ) {
            Text(
                text = readLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
