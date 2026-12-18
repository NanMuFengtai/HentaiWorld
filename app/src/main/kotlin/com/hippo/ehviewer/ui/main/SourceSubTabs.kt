package com.hippo.ehviewer.ui.main

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.ui.navItemsOf

data class SubTab(val key: String, val label: Int, val icon: ImageVector)

internal fun sourceTabs(site: Int, signedIn: Boolean): List<SubTab> {
    val prefix = when (site) {
        Sites.NHENTAI -> "nh"
        Sites.HITOMI -> "hitomi"
        Sites.HTMANGA -> "htmanga"
        Sites.JM -> "jm"
        Sites.PICACG -> "picacg"
        else -> "eh"
    }
    return navItemsOf(site, signedIn).map { item ->
        val module = when (item.label) {
            R.string.subscription -> "subscription"
            R.string.whats_hot, R.string.nhentai_popular, R.string.hitomi_popular, R.string.picacg_popular -> "popular"
            R.string.toplist -> "toplist"
            R.string.favourite, R.string.nhentai_favorites, R.string.picacg_favorites, R.string.jm_favorites -> "favorites"
            R.string.nhentai_tags -> "tags"
            R.string.picacg_category -> "category"
            else -> "home"
        }
        SubTab("$prefix-$module", if (module == "home") R.string.homepage else item.label, item.icon)
    }.also { tabs ->
        require(tabs.distinctBy { it.key }.size == tabs.size) { "Duplicate section key: $prefix" }
    }
}

@Composable
fun SourceSubTabStrip(
    tabs: List<SubTab>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.size < 2) return
    val scrollToTop = LocalSourcePagerScrollToTop.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { entry ->
            val active = entry.key == selectedKey
            val colors = MaterialTheme.colorScheme
            val foreground = if (active) colors.primary else colors.onSurfaceVariant
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .selectable(active, role = Role.Tab) {
                        if (active) {
                            scrollToTop?.request()
                        } else {
                            onSelect(entry.key)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .drawBehind {
                            if (active) {
                                drawRect(
                                    foreground,
                                    topLeft = androidx.compose.ui.geometry.Offset(12.dp.toPx(), size.height - 2.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(size.width - 24.dp.toPx(), 2.dp.toPx()),
                                )
                            }
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(id = entry.label),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = foreground,
                    )
                }
            }
        }
    }
}
