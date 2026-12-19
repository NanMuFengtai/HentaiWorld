package com.hippo.ehviewer.ui.settings

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.reader.ColorFilterSetting
import com.hippo.ehviewer.ui.reader.ReaderGeneralSetting
import com.hippo.ehviewer.ui.reader.ReaderModeSetting
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/**
 * 阅读器设置独立页：和阅读器内设置面板读同一批 Settings，不存两份。
 * 三段复用 ReaderModeSetting / ReaderGeneralSetting / ColorFilterSetting，只是不再各自滚动。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.ReaderSettingsScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = R.string.settings_item_reader)) },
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
            SettingsGroupHeader(stringResource(R.string.pref_category_reading_mode))
            ReaderModeSetting(isWebtoon = false, scrollable = false, showBothViewers = true)
            SettingsGroupHeader(stringResource(R.string.pref_category_general))
            ReaderGeneralSetting(scrollable = false)
            SettingsGroupHeader(stringResource(R.string.custom_filter))
            ColorFilterSetting(scrollable = false)
        }
    }
}
