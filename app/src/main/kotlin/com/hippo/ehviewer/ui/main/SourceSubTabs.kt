package com.hippo.ehviewer.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ehviewer.core.i18n.R
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { entry ->
            val active = entry.key == selectedKey
            val colors = MaterialTheme.colorScheme
            val foreground = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant
            Row(
                modifier = Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (active) colors.primaryContainer else colors.surfaceVariant)
                    .selectable(active, role = Role.Tab) { onSelect(entry.key) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = entry.icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = foreground,
                )
                Spacer(Modifier.width(5.dp))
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
