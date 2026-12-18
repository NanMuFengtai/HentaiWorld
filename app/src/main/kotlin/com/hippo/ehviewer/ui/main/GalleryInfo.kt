package com.hippo.ehviewer.ui.main

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.GalleryInfo
import com.ehviewer.core.model.GalleryInfo.Companion.NOT_FAVORITED
import com.ehviewer.core.ui.component.CrystalCard
import com.ehviewer.core.ui.component.ElevatedCard
import com.ehviewer.core.ui.component.GalleryListCardRating
import com.ehviewer.core.ui.util.SharedElementBox
import com.ehviewer.core.ui.util.TransitionsVisibilityScope
import com.ehviewer.core.ui.util.listThumbGenerator
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.client.EhUtils
import com.hippo.ehviewer.download.DownloadManager
import com.hippo.ehviewer.ui.common.CardReadState
import com.hippo.ehviewer.ui.common.cardReadProgress
import com.hippo.ehviewer.ui.common.hasVisibleRating
import com.hippo.ehviewer.ui.common.pagesMetaText
import com.hippo.ehviewer.ui.common.visibleUploader
import com.hippo.ehviewer.ui.screen.collectListThumbSizeAsState
import com.hippo.ehviewer.util.FavouriteStatusRouter

@Composable
context(_: SharedTransitionScope, _: TransitionsVisibilityScope)
fun GalleryInfoListItem(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    info: GalleryInfo,
    showPages: Boolean,
    showProgress: Boolean,
    modifier: Modifier = Modifier,
    isInFavScene: Boolean = false,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) = CrystalCard(
    modifier = modifier,
    onClick = onClick,
    onLongClick = onLongClick,
    interactionSource = interactionSource,
) {
    // 卡片外层不再固定高度（信息少时自然收缩），但封面必须有确定尺寸：
    // 只按高度定宽（0.67 比例），否则在无界高度约束下 aspectRatio 会先按整行宽度定宽，把文字列挤成 0 宽。
    val thumbHeight by collectListThumbSizeAsState()
    val pagesUnit = stringResource(R.string.unit_pages)
    val chaptersUnit = stringResource(R.string.unit_chapters)
    val downloaded by DownloadManager.collectContainDownloadInfo(info.site, info.gid)
    val readProgress = if (showProgress) {
        remember(info.site, info.gid) { EhDB.getReadProgressFlow(info.site, info.gid) }.collectAsState(0).value
    } else {
        0
    }
    val readState = cardReadProgress(readProgress, info.pages)
    val pagesText = if (showPages) pagesMetaText(info.pages, null, pagesUnit, chaptersUnit) else null
    val uploader = visibleUploader(info.uploader)
    val showFav by FavouriteStatusRouter.collectAsState(info) { it.favoriteSlot != NOT_FAVORITED || it.localFavorited }
    Row {
        Box(modifier = Modifier.height(thumbHeight).aspectRatio(DEFAULT_RATIO, matchHeightConstraintsFirst = true)) {
            with(listThumbGenerator) {
                EhThumbCard(
                    key = info,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            CardReadProgressBar(readState, Modifier.align(Alignment.BottomStart))
            CardStatusBadges(
                downloaded = downloaded,
                readState = if (showProgress) readState.state else CardReadState.None,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            )
        }
        Column(modifier = Modifier.padding(start = 8.dp, top = 2.dp, end = 4.dp, bottom = 4.dp)) {
            Text(
                text = EhUtils.getSuitableTitle(info),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            val favoriteNote = if (isInFavScene) info.favoriteNote?.takeIf { it.isNotBlank() } else null
            if (uploader != null || favoriteNote != null || (!isInFavScene && showFav)) {
                ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (uploader != null) {
                            Text(
                                text = uploader,
                                modifier = Modifier.alignByBaseline().alpha(if (info.disowned) 0.5f else 1f),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        if (isInFavScene) {
                            favoriteNote?.let {
                                Text(text = it, modifier = Modifier.alignByBaseline(), fontStyle = FontStyle.Italic)
                            }
                        } else if (showFav) {
                            Icon(
                                Icons.Default.Favorite,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).align(Alignment.CenterVertically),
                            )
                            info.favoriteName?.takeIf { it.isNotBlank() }?.let {
                                Text(text = it, modifier = Modifier.alignByBaseline())
                            }
                        }
                    }
                }
            }
            val showRating = hasVisibleRating(info.rating)
            if (showRating || info.simpleLanguage != null || pagesText != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Place the rating near the uploader text as there's more visual space
                    if (showRating) {
                        GalleryListCardRating(rating = info.rating, modifier = Modifier.padding(top = 1.dp, bottom = 3.dp))
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    info.simpleLanguage?.let {
                        Text(text = it)
                    }
                    if (pagesText != null) {
                        Text(text = if (readProgress > 0) "${readProgress + 1}/${info.pages} $pagesUnit" else pagesText)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val categoryColor = EhUtils.getCategoryColor(info.category)
                val categoryText = EhUtils.getCategory(info.category).uppercase()
                Text(
                    text = categoryText,
                    modifier = Modifier.clip(ShapeDefaults.Small).background(categoryColor).padding(vertical = 2.dp, horizontal = 8.dp),
                    color = EhUtils.getCategoryTextColor(categoryColor),
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(text = info.posted.orEmpty())
            }
        }
    }
}

@Composable
context(_: SharedTransitionScope, _: TransitionsVisibilityScope)
fun GalleryInfoGridItem(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    info: GalleryInfo,
    modifier: Modifier = Modifier,
    showLanguage: Boolean = true,
    showPages: Boolean = true,
    showProgress: Boolean = true,
    showFavoriteStatus: Boolean = true,
    /** 封面右上角的额外入口（例如下载卡片的「更多」）；有它时分类/页数角标左移让位。 */
    cornerAction: (@Composable () -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) = ElevatedCard(
    modifier = modifier,
    onClick = onClick,
    onLongClick = onLongClick,
    interactionSource = interactionSource,
) {
    val downloaded by DownloadManager.collectContainDownloadInfo(info.site, info.gid)
    val readProgress = if (showProgress) {
        remember(info.site, info.gid) { EhDB.getReadProgressFlow(info.site, info.gid) }.collectAsState(0).value
    } else {
        0
    }
    val readState = cardReadProgress(readProgress, info.pages)
    Box {
        with(listThumbGenerator) {
            SharedElementBox(key = "${info.gid}", shape = ShapeDefaults.Medium) {
                var ratio by remember(info) {
                    val ratio = if (info.thumbHeight != 0) {
                        (info.thumbWidth.toFloat() / info.thumbHeight).coerceIn(MIN_RATIO, MAX_RATIO)
                    } else {
                        DEFAULT_RATIO
                    }
                    mutableFloatStateOf(ratio)
                }
                AsyncImage(
                    model = requestOf(info),
                    contentDescription = null,
                    modifier = Modifier.aspectRatio(ratio),
                    onSuccess = {
                        ratio = (it.result.image.width.toFloat() / it.result.image.height).coerceIn(MIN_RATIO, MAX_RATIO)
                    },
                )
            }
        }
        Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(end = if (cornerAction != null) 48.dp else 0.dp),
            horizontalAlignment = Alignment.End,
        ) {
            val categoryColor = EhUtils.getCategoryColor(info.category)
            Badge(
                modifier = Modifier.widthIn(min = 32.dp).height(24.dp),
                containerColor = categoryColor,
                contentColor = EhUtils.getCategoryTextColor(categoryColor),
            ) {
                val shouldShowLanguage = showLanguage && info.simpleLanguage != null
                if (showPages && info.pages > 0) {
                    Text(text = if (readProgress > 0) "${readProgress + 1}/${info.pages}" else "${info.pages}")
                    if (shouldShowLanguage) {
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                }
                if (shouldShowLanguage) {
                    Text(text = info.simpleLanguage.orEmpty())
                }
            }
            // 右上角已被 E 站分类/页数角标占用时，状态角标贴在其下方，仍留在右上角区域。
            CardStatusBadges(
                downloaded = downloaded,
                readState = if (showProgress) readState.state else CardReadState.None,
                modifier = Modifier.padding(top = 2.dp, end = 2.dp),
            )
        }
        cornerAction?.let { action ->
            Box(modifier = Modifier.align(Alignment.TopEnd)) { action() }
        }
        CardReadProgressBar(readState, Modifier.align(Alignment.BottomStart))
        if (showFavoriteStatus) {
            val isFavorited by FavouriteStatusRouter.collectAsState(info) { it.favoriteSlot != NOT_FAVORITED || it.localFavorited }
            if (isFavorited) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp),
                    tint = EhUtils.favoriteIconColor,
                )
            }
        }
    }
}

private const val MIN_RATIO = 0.5F
private const val MAX_RATIO = 1.5F
const val DEFAULT_RATIO = 0.67F
