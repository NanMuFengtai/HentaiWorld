package com.hippo.ehviewer.ui.screen.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R

/** 作者行里的一项；[onClick] 为 null 表示该源不支持按作者搜索，显示普通文字。 */
data class DetailAuthor(val name: String, val onClick: (() -> Unit)? = null)

/**
 * 作者/上传者行：`作者：a / b`。可点的名字用主色、可点；不可点的用 onSurfaceVariant 普通文字。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailAuthorRow(
    label: String,
    authors: List<DetailAuthor>,
    modifier: Modifier = Modifier,
) {
    if (authors.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        // 用应用当前生效的本地化配置，跟随 AppCompatDelegate.setApplicationLocales 的应用内切语言。
        val language = LocalConfiguration.current.locales[0].language
        Text(
            text = detailAuthorLabel(label, detailAuthorUsesFullWidthColon(language)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        authors.forEachIndexed { index, author ->
            if (index > 0) {
                Text(
                    text = "/",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            val onClick = author.onClick
            if (onClick != null) {
                DetailAuthorLink(text = author.name, onClick = onClick)
            } else {
                Text(
                    text = author.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** 作者/上传者前缀：中文、日文用全角冒号，其它语言用半角冒号加空格。 */
internal fun detailAuthorLabel(label: String, fullWidthColon: Boolean): String = if (fullWidthColon) "$label：" else "$label: "

/** 按应用当前语言决定作者前缀冒号：中文/日文全角，其它语言半角。 */
internal fun detailAuthorUsesFullWidthColon(language: String): Boolean = language == "zh" || language == "ja"

/** 可点作者名：主色，触控至少 48dp。 */
@Composable
fun DetailAuthorLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    )
}

/**
 * 可搜索的标签胶囊：点击按该标签搜索，长按弹「在当前来源搜索 / 复制标签」。
 * 外层 48dp 触控区，内层保持现有胶囊视觉（~28dp 高、labelMedium）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailTagChip(
    text: String,
    onClick: () -> Unit,
    onCopy: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val searchLabel = stringResource(R.string.detail_search_tag)
    val copyLabel = stringResource(R.string.detail_copy_tag)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .combinedClickable(
                onClickLabel = "$searchLabel $text",
                onLongClickLabel = if (onCopy != null) copyLabel else null,
                onClick = onClick,
                onLongClick = if (onCopy != null) ({ menuExpanded = true }) else null,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(64.dp))
                .background(MaterialTheme.colorScheme.tertiaryContainer)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onCopy != null) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(searchLabel) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text(copyLabel) },
                    onClick = {
                        menuExpanded = false
                        onCopy()
                    },
                )
            }
        }
    }
}

/** 标签分组的命名空间胶囊（不可点，沿用主色容器）。 */
@Composable
fun DetailTagGroupLabel(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(64.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 不可搜索的标签：无底色、无圆角、无点击。 */
@Composable
fun DetailPlainTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 8.dp),
    )
}
