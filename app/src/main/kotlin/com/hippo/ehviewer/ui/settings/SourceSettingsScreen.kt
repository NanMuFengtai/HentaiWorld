package com.hippo.ehviewer.ui.settings

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.sourceNameRes
import com.hippo.ehviewer.ui.destinations.EhScreenDestination
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/**
 * 内容来源设置：列出六源；当前只有 E-Hentai 有独立设置页（EhScreen），
 * 其余五源没有可挂的真实设置项，保留为不可点行，不造空页。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.SourceSettingsScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = R.string.settings_item_sources)) },
                navigationIcon = { NavigationIcon() },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .verticalScroll(rememberScrollState()),
        ) {
            Sites.all.forEach { site ->
                val titleRes = sourceNameRes(site)
                if (site == Sites.EH) {
                    PreferenceHeader(
                        icon = Icons.Default.Public,
                        title = titleRes,
                        childRoute = EhScreenDestination,
                        navigator = navigator,
                    )
                } else {
                    me.zhanghai.compose.preference.Preference(
                        title = { Text(text = stringResource(titleRes)) },
                        summary = { Text(text = stringResource(R.string.settings_sources_no_settings)) },
                        icon = { Icon(imageVector = Icons.Default.Public, contentDescription = null) },
                        onClick = null,
                    )
                }
            }
        }
    }
}
