package com.hippo.ehviewer.ui.screen

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.collectAsState
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorClassification
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.ErrorNotice
import com.hippo.ehviewer.ui.common.rememberRateLimitCountdown
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.tools.ReleaseNotes
import com.hippo.ehviewer.update.Updater
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 检查更新：读 GitHub Release，下载 APK，校验后调系统安装器。
 * 默认同时检查新仓 NanMuFengtai/HentaiWorld 与旧仓 NanMuFengtai/ehviewer-pro-apk；
 * Settings.updateRepo 被设成其它自定义 owner/repo 时只查那个源，界面上不展示。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.UpdateScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repoState = Settings.updateRepo.collectAsState()

    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloadedLabel by remember { mutableStateOf("") }
    var release by remember { mutableStateOf<Updater.Release?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<ErrorClassification?>(null) }
    var failedDownload by remember { mutableStateOf<Updater.Release?>(null) }
    var checkedAt by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var downloadToken by remember { mutableStateOf(0) }
    var failureToken by remember { mutableStateOf(0L) }
    // 用组合期的 Locale，避免在 onClick 里读 Locale.getDefault()（NonObservableLocale）
    val javaLocale = LocalLocale.current.platformLocale
    val rateLimitedFailure = failure?.kind == ErrorKind.RATE_LIMITED
    val failureCountdown = rememberRateLimitCountdown(
        retryAfterSeconds = failure?.retryAfterSeconds,
        enabled = rateLimitedFailure,
        resetKey = failureToken,
    )
    val downloadBlocked = rateLimitedFailure && failureCountdown.active

    fun check() {
        if (checking || downloading || (rateLimitedFailure && failureCountdown.active)) return
        checking = true
        message = null
        failure = null
        failedDownload = null
        release = null
        scope.launch {
            try {
                val latest = Updater.checkLatestFrom(Updater.reposForSetting(repoState.value))
                checkedAt = SimpleDateFormat("HH:mm:ss", javaLocale).format(Date())
                if (latest == null) {
                    message = "暂未找到可用的发布版本"
                } else if (Updater.isNewer(latest)) {
                    release = latest
                    message = null
                } else {
                    message = "已是最新版本"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = null
                failedDownload = null
                failureToken += 1L
                failure = ErrorMapper.classify(e, ErrorContext.UPDATE)
            } finally {
                checking = false
            }
        }
    }

    /**
     * 没给「安装未知应用」授权就先跳去授权页，别让用户先下一个 12 MB 再被告知装不上。
     */
    fun ensureInstallPermission(): Boolean {
        if (Updater.canInstallPackages(context)) return true
        Updater.openInstallPermission(context)
        message = "已跳到系统的授权页：给 HentaiWorld 打开「安装未知应用」，回来再点一次下载"
        return false
    }

    fun downloadAndInstall(target: Updater.Release) {
        if (downloading || (rateLimitedFailure && failureCountdown.active)) return
        if (!ensureInstallPermission()) return
        downloading = true
        failure = null
        failedDownload = null
        message = null
        progress = 0f
        downloadedLabel = ""
        // 每次下载一个编号，旧任务即使还在回调也写不进新一次的进度
        val token = ++downloadToken
        downloadJob = scope.launch {
            try {
                val file = Updater.download(context, target) { done, total ->
                    if (token != downloadToken) return@download
                    progress = if (total > 0) (done.toFloat() / total) else 0f
                    downloadedLabel = formatSize(done) + if (total > 0) " / " + formatSize(total) else ""
                }
                if (token != downloadToken) return@launch
                val integrityOk = Updater.verify(file, target)
                val identity = if (integrityOk) Updater.verifyApkIdentity(context, file) else Updater.IdentityCheck.Ok
                if (integrityOk && identity == Updater.IdentityCheck.Ok) {
                    downloading = false
                    // 下载这几分钟里用户可能把授权关掉了，装之前再问一次
                    if (ensureInstallPermission()) {
                        Updater.install(context, file)
                    }
                } else {
                    message = when {
                        !integrityOk -> "下载的文件校验失败（缺少摘要或内容不符），已丢弃，请重试"
                        identity == Updater.IdentityCheck.SignerMismatch -> "安装包签名与当前应用不一致，已拒绝安装"
                        identity == Updater.IdentityCheck.PackageMismatch -> "下载的文件不是本应用的安装包，已拒绝安装"
                        else -> "安装包版本不比当前版本新，已拒绝安装"
                    }
                    file.delete()
                    downloading = false
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                message = null
                failureToken += 1L
                failure = ErrorMapper.classify(e, ErrorContext.UPDATE)
                failedDownload = target
                downloading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "检查更新", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { NavigationIcon() },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = "当前版本", style = MaterialTheme.typography.titleSmall)
            Text(
                text = Updater.currentVersionLine(),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "构建时间：" + SimpleDateFormat("yyyy-MM-dd HH:mm", javaLocale)
                    .format(Date(Updater.currentBuildTime() * 1000)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { check() },
                    enabled = !checking && !downloading && !downloadBlocked,
                ) {
                    Text(if (checking) "检查中…" else "检查更新")
                }
                if (checking) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                checkedAt?.let {
                    Text(
                        text = "上次检查 $it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (it.contains("校验失败") || it.contains("已拒绝")) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            failure?.let { classification ->
                val rateLimited = classification.kind == ErrorKind.RATE_LIMITED
                val retry = {
                    val target = failedDownload
                    failure = null
                    failedDownload = null
                    if (target != null) downloadAndInstall(target) else check()
                }
                ErrorNotice(
                    classification = classification,
                    actionHandlers = if (rateLimited) {
                        mapOf(ErrorAction.RETRY_LATER to retry, ErrorAction.RETRY to retry)
                    } else {
                        mapOf(ErrorAction.RETRY to retry)
                    },
                    actions = if (rateLimited) listOf(ErrorAction.RETRY_LATER) else listOf(ErrorAction.RETRY),
                    loading = checking || downloading,
                    countdown = if (rateLimited) failureCountdown else null,
                    rateLimitKey = failureToken,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            release?.let { latest ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "新版本 ${latest.title}（${latest.displayTime}）",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (latest.notes.isNotBlank()) {
                    ReleaseNotes(
                        text = latest.notes.trim(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    text = "安装包 " + formatSize(latest.apkSize) + (if (latest.sha256 != null) " · 含 SHA256 校验" else ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (downloading) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = downloadedLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { if (!downloadBlocked) downloadAndInstall(latest) },
                        enabled = !downloading && !downloadBlocked,
                        modifier = Modifier.fillMaxWidth(0.6f),
                    ) {
                        Text(if (downloading) "下载中…" else "下载并安装")
                    }
                    if (downloading) {
                        OutlinedButton(onClick = {
                            downloadToken += 1
                            downloadJob?.cancel()
                            downloadJob = null
                            progress = 0f
                            downloadedLabel = ""
                            downloading = false
                            Toast.makeText(context, "已取消下载", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("取消")
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "第一次更新会跳到系统的「安装未知应用」授权页，给 HentaiWorld 打上勾再回来点下载。" +
                    "更新只能装同一个签名的包，换签名必须先卸载。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "未知大小"
    val mb = bytes / 1024.0 / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}
