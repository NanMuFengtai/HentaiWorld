package com.hippo.ehviewer.ui.screen.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R

/**
 * 六源详情页共用的信息头：封面 + 标题 + 作者/上传者 + 元信息 + 编号行 + 附加信息。
 *
 * 没数据的行直接不渲染（不占空行）。[titleMenu] 用来把 ⋮ 菜单锚在标题下方，
 * 这样长按标题和点顶栏 ⋮ 打开的是同一份菜单。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailInfoHeader(
    cover: @Composable () -> Unit,
    title: String,
    onTitleLongClick: (() -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,
    subtitle: String? = null,
    author: (@Composable () -> Unit)? = null,
    meta: String? = null,
    displayId: String? = null,
    copyId: String? = null,
    onCopyId: (() -> Unit)? = null,
    infoLine: String? = null,
    extra: (@Composable () -> Unit)? = null,
    titleMenu: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onHeaderClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onHeaderClick)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box {
                cover()
            }
            Spacer(Modifier.width(DetailStyle.coverGap))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (onTitleLongClick != null) {
                                    Modifier.combinedClickable(
                                        onClick = onHeaderClick ?: {},
                                        onLongClick = onTitleLongClick,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    titleMenu?.invoke()
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                author?.invoke()
                if (!meta.isNullOrBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!displayId.isNullOrBlank() && copyId != null && onCopyId != null) {
                    DetailIdRow(displayId = displayId, onCopy = onCopyId)
                }
                if (!infoLine.isNullOrBlank()) {
                    Text(
                        text = infoLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (extra != null) {
            Spacer(Modifier.height(8.dp))
            extra()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailIdRow(displayId: String, onCopy: () -> Unit) {
    val copyLabel = stringResource(R.string.detail_copy_id)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.detail_label_id, displayId),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(MaterialTheme.shapes.small)
                // 禁漫原来就支持长按编号复制；短按与长按统一走同一个复制动作。
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = copyLabel,
                    onLongClickLabel = copyLabel,
                    onClick = onCopy,
                    onLongClick = onCopy,
                )
                .padding(vertical = 4.dp),
        )
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = copyLabel,
            )
        }
    }
}
