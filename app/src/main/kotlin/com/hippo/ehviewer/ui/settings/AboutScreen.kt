package com.hippo.ehviewer.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ehviewer.core.files.delete
import com.ehviewer.core.i18n.R
import com.ehviewer.core.util.launch
import com.ehviewer.core.util.withUIContext
import com.hippo.ehviewer.BuildConfig
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.asMutableState
import com.hippo.ehviewer.download.downloadLocation
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.openBrowser
import com.hippo.ehviewer.ui.tools.DialogState
import com.hippo.ehviewer.ui.tools.ReleaseNotes
import com.hippo.ehviewer.ui.tools.awaitConfirmationOrCancel
import com.hippo.ehviewer.update.Updater
import com.hippo.ehviewer.updater.AppUpdater
import com.hippo.ehviewer.updater.Release
import com.hippo.ehviewer.updater.UpdateDelivery
import com.hippo.ehviewer.util.AppConfig
import com.hippo.ehviewer.util.ReadableTime
import com.hippo.ehviewer.util.displayString
import com.hippo.ehviewer.util.installPackage
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import moe.tarsin.coroutines.runSuspendCatching
import moe.tarsin.snackbar
import moe.tarsin.string

@Composable
@Stable
private fun versionCode() = "${BuildConfig.VERSION_NAME} (${BuildConfig.COMMIT_SHA})\n" + stringResource(R.string.settings_about_commit_time, AppConfig.commitTime)

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.AboutScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    fun launchSnackbar(message: String) = launch { snackbar(message) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = R.string.settings_about)) },
                navigationIcon = { NavigationIcon() },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        Column(modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection).verticalScroll(rememberScrollState()).padding(paddingValues)) {
            // 原作者、声明、许可证、仓库链接一律不显示：这是自家 App，
            // 那些条目对用户没有任何可做的事，只是干扰。
            Preference(
                title = stringResource(id = R.string.settings_about_version),
                summary = versionCode(),
            )
            SwitchPreference(
                title = stringResource(id = R.string.backup_before_update),
                state = Settings.backupBeforeUpdate.asMutableState(),
            )
            SwitchPreference(
                title = stringResource(id = R.string.use_ci_update_channel),
                state = Settings.useCIUpdateChannel.asMutableState(),
            )
            SimpleMenuPreferenceInt(
                title = stringResource(id = R.string.auto_updates),
                entry = com.hippo.ehviewer.R.array.update_frequency,
                entryValueRes = com.hippo.ehviewer.R.array.update_frequency_values,
                state = Settings.updateIntervalDays.asMutableState(),
            )
            WorkPreference(title = stringResource(id = R.string.settings_about_check_for_updates)) {
                runSuspendCatching {
                    AppUpdater.checkForUpdate(true)?.let { showNewVersion(it) } ?: launchSnackbar(string(R.string.already_latest_version))
                }.onFailure {
                    launchSnackbar(
                        string(
                            com.hippo.ehviewer.error.ErrorMapper.classify(
                                it,
                                com.hippo.ehviewer.error.ErrorContext.UPDATE,
                            ).titleRes,
                        ),
                    )
                }
            }
        }
    }
}

context(ctx: Context, _: DialogState)
suspend fun showNewVersion(release: Release) {
    awaitConfirmationOrCancel(
        confirmText = R.string.download,
        title = R.string.new_version_available,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                text = release.version,
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(16.dp))
            if (release.delivery == UpdateDelivery.BROWSER) {
                Text(text = stringResource(R.string.ci_snapshot_download_hint))
                Spacer(modifier = Modifier.height(16.dp))
            }
            ReleaseNotes(text = release.changelog, modifier = Modifier.fillMaxWidth())
        }
    }
    if (Settings.backupBeforeUpdate.value) {
        val time = ReadableTime.getFilenamableTime()
        EhDB.exportDB(downloadLocation / "$time.db")
    }
    if (release.delivery == UpdateDelivery.BROWSER) {
        openBrowser(release.downloadLink)
        return
    }
    // TODO: Download in the background and show progress in notification
    val path = AppConfig.tempDir / "update.apk"
    AppUpdater.downloadUpdate(release.downloadLink, path.apply { delete() })
    val file = path.toFile()
    // 下载后、装之前必须校验：发布说明里的 SHA256 缺失或内容不符一律丢弃；
    // 再核对包名、versionCode、签名证书与当前应用一致，防降级/同版重装/换包。
    val expectedSha = Updater.parseSha256(release.changelog)
    val integrityOk = expectedSha != null && file.isFile && file.length() > 0 && Updater.sha256(file) == expectedSha
    if (!integrityOk) {
        file.delete()
        Toast.makeText(ctx, "更新包校验失败（缺少摘要或内容不符），已丢弃下载，请重试", Toast.LENGTH_LONG).show()
        return
    }
    val identity = Updater.verifyApkIdentity(ctx, file)
    if (identity != Updater.IdentityCheck.Ok) {
        file.delete()
        val reason = when (identity) {
            Updater.IdentityCheck.SignerMismatch -> "签名与当前应用不一致"
            Updater.IdentityCheck.PackageMismatch -> "不是本应用的安装包"
            Updater.IdentityCheck.VersionNotNewer -> "版本不比当前版本新"
            Updater.IdentityCheck.Ok -> ""
        }
        Toast.makeText(ctx, "更新包校验失败（$reason），已拒绝安装", Toast.LENGTH_LONG).show()
        return
    }
    withUIContext { installPackage(file) }
}
