package com.hippo.ehviewer.ui.screen.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ehviewer.core.i18n.R

/** 详情页 ⋮ 菜单的标准项；源特有项统一并进 [EXTRA]，排在最后。 */
enum class DetailMenuKey { COPY_TITLE, COPY_ID, COPY_LINK, SHARE, SEARCH_TITLE, EXTRA }

/** 源特有菜单项的展示模型（E 站的「添加标签/刷新/…」等后续接入）。 */
data class DetailExtraItem(val key: String, val label: String, val onClick: () -> Unit)

/** 已解析好文案与回调的菜单项。 */
data class DetailMenuItem(val key: DetailMenuKey, val label: String, val onClick: () -> Unit)

/**
 * 只算菜单项的顺序与可见性：不可用项整项不出现；EXTRA 永远在最后。
 *
 * 标题为空时不出现「复制标题」与「使用标题跨源搜索」。
 */
fun buildDetailMenuKeys(
    hasCopyId: Boolean,
    hasLink: Boolean,
    hasTitle: Boolean,
    hasExtra: Boolean = false,
): List<DetailMenuKey> = buildList {
    if (hasTitle) add(DetailMenuKey.COPY_TITLE)
    if (hasCopyId) add(DetailMenuKey.COPY_ID)
    if (hasLink) add(DetailMenuKey.COPY_LINK)
    add(DetailMenuKey.SHARE)
    if (hasTitle) add(DetailMenuKey.SEARCH_TITLE)
    if (hasExtra) add(DetailMenuKey.EXTRA)
}

/** 标准项文案；[DetailMenuKey.EXTRA] 的文案由调用方自己给。 */
@Composable
fun detailMenuLabel(key: DetailMenuKey): String = when (key) {
    DetailMenuKey.COPY_TITLE -> stringResource(R.string.detail_copy_title)
    DetailMenuKey.COPY_ID -> stringResource(R.string.detail_copy_id)
    DetailMenuKey.COPY_LINK -> stringResource(R.string.detail_copy_link)
    DetailMenuKey.SHARE -> stringResource(R.string.detail_share_work)
    DetailMenuKey.SEARCH_TITLE -> stringResource(R.string.detail_search_by_title)
    DetailMenuKey.EXTRA -> ""
}

/**
 * 按页面数据生成标准菜单项（复制标题/编号/链接、分享、标题跨源搜索），再追加源特有项。
 * 页面只需要提供回调，不用每源重复拼顺序和文案。
 */
@Composable
fun rememberStandardDetailMenuItems(
    title: String,
    copyId: String?,
    link: String?,
    displayId: String? = copyId,
    onCopy: (text: String, message: String) -> Unit,
    onShare: (String) -> Unit,
    onSearchByTitle: (String) -> Unit,
    extraItems: List<DetailExtraItem> = emptyList(),
): List<DetailMenuItem> {
    val safeTitle = title.trim()
    val keys = buildDetailMenuKeys(
        hasCopyId = !copyId.isNullOrBlank(),
        hasLink = !link.isNullOrBlank(),
        hasTitle = safeTitle.isNotEmpty(),
        hasExtra = extraItems.isNotEmpty(),
    )
    val copyTitleLabel = stringResource(R.string.detail_copy_title)
    val copyIdLabel = stringResource(R.string.detail_copy_id)
    val copyLinkLabel = stringResource(R.string.detail_copy_link)
    val shareLabel = stringResource(R.string.detail_share_work)
    val searchLabel = stringResource(R.string.detail_search_by_title)
    val copiedTitle = stringResource(R.string.detail_copied_title)
    val copiedId = displayId?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.detail_copied_id, it) }
        .orEmpty()
    val copiedLink = stringResource(R.string.detail_copied_link)
    val items = mutableListOf<DetailMenuItem>()
    keys.forEach { key ->
        when (key) {
            DetailMenuKey.COPY_TITLE -> items += DetailMenuItem(key, copyTitleLabel) {
                onCopy(safeTitle, copiedTitle)
            }
            DetailMenuKey.COPY_ID -> items += DetailMenuItem(key, copyIdLabel) {
                onCopy(copyId.orEmpty(), copiedId)
            }
            DetailMenuKey.COPY_LINK -> items += DetailMenuItem(key, copyLinkLabel) {
                onCopy(link.orEmpty(), copiedLink)
            }
            DetailMenuKey.SHARE -> items += DetailMenuItem(key, shareLabel) {
                onShare(if (link.isNullOrBlank()) safeTitle else "$safeTitle\n$link")
            }
            DetailMenuKey.SEARCH_TITLE -> items += DetailMenuItem(key, searchLabel) {
                onSearchByTitle(safeTitle)
            }
            DetailMenuKey.EXTRA -> extraItems.forEach { extra ->
                items += DetailMenuItem(DetailMenuKey.EXTRA, extra.label, extra.onClick)
            }
        }
    }
    return items
}

/**
 * 详情页更多菜单。[items] 已按页面顺序解析好；点任意一项先收起再执行回调。
 */
@Composable
fun DetailMoreMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<DetailMenuItem>,
    modifier: Modifier = Modifier,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        items.forEach { item ->
            DropdownMenuItem(
                text = { Text(item.label) },
                onClick = {
                    onDismiss()
                    item.onClick()
                },
            )
        }
    }
}

/**
 * 顶栏右上角 ⋮ 按钮 + 同一份详情菜单：菜单挂在按钮所在的 Box 上，
 * 从按钮下方展开；标题长按打开的也是这份菜单，锚点同样落在顶栏按钮处。
 */
@Composable
fun DetailTopBarMoreMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<DetailMenuItem>,
) {
    Box {
        IconButton(onClick = { onExpandedChange(true) }) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.more),
            )
        }
        DetailMoreMenu(
            expanded = expanded,
            onDismiss = { onExpandedChange(false) },
            items = items,
        )
    }
}
