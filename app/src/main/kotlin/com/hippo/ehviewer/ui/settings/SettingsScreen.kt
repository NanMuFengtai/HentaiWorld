package com.hippo.ehviewer.ui.settings

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Adb
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState as collectStateFlow
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.BuildConfig
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.block.AutoBlockStore
import com.hippo.ehviewer.collectAsState
import com.hippo.ehviewer.jm.JmAuth
import com.hippo.ehviewer.nhentai.NhentaiSession
import com.hippo.ehviewer.picacg.PicacgRepository
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.destinations.AboutScreenDestination
import com.hippo.ehviewer.ui.destinations.AccountsScreenDestination
import com.hippo.ehviewer.ui.destinations.AdvancedScreenDestination
import com.hippo.ehviewer.ui.destinations.AppearanceScreenDestination
import com.hippo.ehviewer.ui.destinations.AutoBlockScreenDestination
import com.hippo.ehviewer.ui.destinations.DownloadScreenDestination
import com.hippo.ehviewer.ui.destinations.LogScreenDestination
import com.hippo.ehviewer.ui.destinations.PrivacyScreenDestination
import com.hippo.ehviewer.ui.destinations.ReaderSettingsScreenDestination
import com.hippo.ehviewer.ui.destinations.SearchBrowseSettingsScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceSettingsScreenDestination
import com.hippo.ehviewer.ui.destinations.StorageScreenDestination
import com.hippo.ehviewer.ui.destinations.SyncBackupScreenDestination
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/** 设置首页：5 组 12 条，顺序固定；摘要只用真实可读值。 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.SettingsScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    LaunchedEffect(Unit) { JmAuth.load() }
    val ehSignedIn by Settings.hasSignedIn.collectAsState()
    val picacgState = PicacgRepository.state
    val autoBlockRules by AutoBlockStore.rules.collectStateFlow()
    val signedInCount = listOf(
        ehSignedIn,
        NhentaiSession.isSignedIn,
        picacgState.signedIn,
        JmAuth.user != null,
    ).count { it }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = R.string.settings)) },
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
            SettingsGroupHeader(stringResource(R.string.settings_group_accounts_sources))
            PreferenceHeader(
                icon = Icons.Default.AccountCircle,
                title = R.string.settings_item_accounts,
                childRoute = AccountsScreenDestination,
                navigator = navigator,
                summary = stringResource(R.string.settings_accounts_signed_in, signedInCount),
            )
            PreferenceHeader(
                icon = Icons.Default.Public,
                title = R.string.settings_item_sources,
                childRoute = SourceSettingsScreenDestination,
                navigator = navigator,
                summary = stringResource(R.string.settings_sources_count, Sites.all.size),
            )

            SettingsGroupHeader(stringResource(R.string.settings_group_browse_reading))
            PreferenceHeader(
                icon = Icons.Default.Palette,
                title = R.string.settings_appearance,
                childRoute = AppearanceScreenDestination,
                navigator = navigator,
            )
            PreferenceHeader(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                title = R.string.settings_item_reader,
                childRoute = ReaderSettingsScreenDestination,
                navigator = navigator,
            )
            PreferenceHeader(
                icon = Icons.Default.Search,
                title = R.string.settings_item_search_browse,
                childRoute = SearchBrowseSettingsScreenDestination,
                navigator = navigator,
            )
            PreferenceHeader(
                icon = Icons.Default.Block,
                title = R.string.auto_block_title,
                childRoute = AutoBlockScreenDestination,
                navigator = navigator,
                summary = if (autoBlockRules.isEmpty()) {
                    stringResource(R.string.auto_block_summary_empty)
                } else {
                    stringResource(R.string.auto_block_summary_count, autoBlockRules.size)
                },
            )

            SettingsGroupHeader(stringResource(R.string.settings_group_download_storage))
            PreferenceHeader(
                icon = Icons.Default.Download,
                title = R.string.settings_item_downloads,
                childRoute = DownloadScreenDestination,
                navigator = navigator,
            )
            PreferenceHeader(
                icon = Icons.Default.Storage,
                title = R.string.settings_item_storage,
                childRoute = StorageScreenDestination,
                navigator = navigator,
            )

            SettingsGroupHeader(stringResource(R.string.settings_group_data_privacy))
            PreferenceHeader(
                icon = Icons.Default.Sync,
                title = R.string.settings_item_sync_backup,
                childRoute = SyncBackupScreenDestination,
                navigator = navigator,
            )
            PreferenceHeader(
                icon = Icons.Default.Security,
                title = R.string.settings_item_privacy_security,
                childRoute = PrivacyScreenDestination,
                navigator = navigator,
            )

            SettingsGroupHeader(stringResource(R.string.settings_group_other))
            PreferenceHeader(
                icon = Icons.Default.Adb,
                title = R.string.settings_item_advanced,
                childRoute = AdvancedScreenDestination,
                navigator = navigator,
            )
            PreferenceHeader(
                icon = Icons.Default.BugReport,
                title = R.string.settings_item_logs,
                childRoute = LogScreenDestination,
                navigator = navigator,
            )
            PreferenceHeader(
                icon = Icons.Default.Info,
                title = R.string.settings_item_about,
                childRoute = AboutScreenDestination,
                navigator = navigator,
                summary = BuildConfig.VERSION_NAME,
            )
        }
    }
}
