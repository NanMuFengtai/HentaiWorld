package com.hippo.ehviewer.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.ehviewer.core.source.RateLimit
import com.hippo.ehviewer.BuildConfig
import com.hippo.ehviewer.error.HttpRateLimitException
import com.hippo.ehviewer.util.AppLog
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.data.release.requirePublicApk

internal const val GITHUB_RATE_LIMIT_MESSAGE = "GitHub 接口限流，请稍后再试"

internal fun isGitHubRateLimitStatus(code: Int): Boolean = code == 403 || code == 429

/** GitHub 403/429 的限流异常：尽量从 `Retry-After` / `X-RateLimit-Reset` 带入等待秒数。 */
internal fun gitHubRateLimitException(
    status: Int,
    retryAfter: String?,
    rateLimitReset: String?,
    nowEpochSeconds: Long,
): HttpRateLimitException? {
    if (!isGitHubRateLimitStatus(status)) return null
    return HttpRateLimitException(
        retryAfterSeconds = RateLimit.parseHeaders(retryAfter, rateLimitReset, nowEpochSeconds),
        message = GITHUB_RATE_LIMIT_MESSAGE,
    )
}

/**
 * `Updater.download` 非成功响应的最终异常：GitHub 403/429 保留响应头里的等待秒数，
 * 其它状态码仍抛原来的 `下载失败：HTTP <code>`（不改下载成功路径/校验/权限门禁）。
 */
internal fun gitHubDownloadFailure(
    status: Int,
    retryAfter: String?,
    rateLimitReset: String?,
    nowEpochSeconds: Long,
): IOException = gitHubRateLimitException(status, retryAfter, rateLimitReset, nowEpochSeconds)
    ?: IOException("下载失败：HTTP $status")

private val RATE_LIMIT_MESSAGE_PATTERN = Regex(
    listOf(
        """\bHTTP(?:\s+status)?\s+(?:403|429)\b""",
        """\bGitHub\s+(?:HTTP\s+)?(?:403|429)\b""",
        """\bClient request invalid:\s*(?:403|429)\b""",
        """\b(?:status(?:\s+code)?|error code)\s*[:=]\s*(?:403|429)\b""",
        """\b(?:403|429)\s+(?:Forbidden|Too Many Requests)\b""",
        """\brate[ -]?limit(?:ed|ing|s)?\b""",
    ).joinToString("|"),
    RegexOption.IGNORE_CASE,
)

/** 严格识别的限流错误文案：只有明确的 HTTP/GitHub 状态格式或限流短语，不匹配任意数字。 */
internal fun isRateLimitMessage(message: String): Boolean {
    val text = message.trim()
    if (text.isEmpty()) return false
    return text == GITHUB_RATE_LIMIT_MESSAGE || RATE_LIMIT_MESSAGE_PATTERN.containsMatchIn(text)
}

internal fun isRateLimitFailure(t: Throwable): Boolean {
    var cur: Throwable? = t
    while (cur != null) {
        if (isRateLimitMessage(cur.message.orEmpty())) return true
        cur = cur.cause
    }
    return false
}

/**
 * 自更新：读 GitHub Release，拿最新 APK，校验后交给系统安装器。
 *
 * 版本比较：tag 能解析成 `vX.Y.Z` 时比版本号；解析不了的老式 `build-<epoch>` tag
 * 退回和 BuildConfig.COMMIT_TIME 比构建时间（相等就是当前版本）。
 * 发布仓过渡期：默认新仓 HentaiWorld，同时兼容旧仓 ehviewer-pro-apk。
 */
object Updater {
    private const val TAG = "Updater"
    const val DEFAULT_REPO = "NanMuFengtai/HentaiWorld"
    const val LEGACY_REPO = "NanMuFengtai/ehviewer-pro-apk"
    val TRANSITION_REPOS: List<String> = listOf(DEFAULT_REPO, LEGACY_REPO)

    /**
     * 设置值决定实际检查的仓库：
     * 默认/新仓/旧仓值都查双源（新仓优先）；其它自定义 owner/repo 只查自定义源。
     */
    internal fun reposForSetting(repo: String): List<String> {
        val clean = normalizeRepo(repo)
        return if (clean == DEFAULT_REPO || clean == LEGACY_REPO) TRANSITION_REPOS else listOf(clean)
    }

    /**
     * 手动检查更新下载前的白名单：允许仓库与 [reposForSetting] 对当前设置的解析结果一致。
     * 在发请求前拒绝非 GitHub 主机、错仓、http、带 query/fragment 或路径穿越的 URL。
     */
    internal fun requireManualUpdateUrl(url: String, repoSetting: String) {
        requirePublicApk(url, reposForSetting(repoSetting))
    }

    private fun normalizeRepo(repo: String): String = repo.trim().trimEnd('/').removePrefix("https://github.com/")

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** 一条可安装的发布。 */
    data class Release(
        val buildTime: Long,
        val tag: String,
        val title: String,
        val notes: String,
        val apkUrl: String,
        val apkSize: Long,
        val sha256: String?,
    ) {
        val displayTime: String
            get() = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                .format(java.util.Date(buildTime * 1000))
    }

    @Serializable
    internal data class ApiRelease(
        val tag_name: String = "",
        val name: String = "",
        val body: String = "",
        @SerialName("published_at") val publishedAt: String = "",
        val assets: List<ApiAsset> = emptyList(),
        val prerelease: Boolean = false,
        val draft: Boolean = false,
    )

    @Serializable
    internal data class ApiAsset(
        val name: String = "",
        @SerialName("browser_download_url") val downloadUrl: String = "",
        val size: Long = 0,
    )

    /** 双源检查里单个仓库的结果：成功（可为 null=无发布）或失败。 */
    internal data class RepoOutcome(
        val repo: String,
        val release: Release? = null,
        val failure: Throwable? = null,
    )

    /** 当前安装包对应的构建时间（秒）。 */
    fun currentBuildTime(): Long = BuildConfig.COMMIT_TIME

    /** 这版 App 的展示信息。 */
    fun currentVersionLine(): String = "${BuildConfig.RAW_VERSION_NAME} · ${BuildConfig.COMMIT_SHA}"

    /**
     * 查最新发布。repo 形如 `owner/name`。
     * 返回 null 表示该仓库还没有任何 release。
     */
    suspend fun checkLatest(repo: String): Release? = withContext(Dispatchers.IO) {
        val clean = normalizeRepo(repo)
        require(clean.count { it == '/' } == 1) { "更新源格式应为 owner/repo" }
        // 不能走 /releases/latest：GitHub 那个接口会排除所有 pre-release，
        // 而 CI 每晚发的就是 -preview，结果检查更新永远看不见新包、永远说「已是最新」。
        val url = "https://api.github.com/repos/$clean/releases?per_page=30"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "EhViewer-Update/${BuildConfig.COMMIT_SHA}")
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (response.code == 404) return@withContext null
            gitHubRateLimitException(
                status = response.code,
                retryAfter = response.header("Retry-After"),
                rateLimitReset = response.header("X-RateLimit-Reset"),
                nowEpochSeconds = Clock.System.now().epochSeconds,
            )?.let { throw it }
            if (!response.isSuccessful) throw IOException("GitHub ${response.code}")
            val releases = json.decodeFromString<List<ApiRelease>>(text)
            val picked = pickNewest(releases) ?: return@withContext null
            val asset = pickApkAsset(picked) ?: throw IOException("这个发布里没有 APK")
            Release(
                buildTime = parseBuildTime(picked.tag_name, picked.body, picked.publishedAt),
                tag = picked.tag_name,
                title = picked.name.ifBlank { picked.tag_name },
                notes = picked.body,
                apkUrl = asset.downloadUrl,
                apkSize = asset.size,
                sha256 = parseSha256(picked.body),
            )
        }
    }

    /**
     * 按顺序检查仓库（新仓在前）：拿到发布就短路，不再查旧仓；只有失败/404/无 release
     * 才继续下一个。所有仓库都失败才抛错，有仓库正常应答但没发布返回 null。
     */
    suspend fun checkLatestFrom(repos: List<String>): Release? {
        val distinct = repos.distinct()
        if (distinct.isEmpty()) return null
        val outcomes = ArrayList<RepoOutcome>(distinct.size)
        for (repo in distinct) {
            val outcome = try {
                RepoOutcome(repo, checkLatest(repo))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                RepoOutcome(repo, failure = t)
            }
            outcomes += outcome
            if (outcome.release != null) break
        }
        return selectLatestFromOutcomes(outcomes)
    }

    /**
     * 顺序检查的收口（不联网，单测直接钉）：
     * - 有任一仓给出 release 就用最先拿到的；
     * - 新仓（第一个）失败、后面的仓也没给出 release（null/404）时，抛前面的 failure，
     *   不能把新仓限流/失败伪装成「已是最新」；多仓失败时限流错误优先；
     * - 第一个仓正常应答且无 release 才返回 null（成功无更新）。
     */
    internal fun selectLatestFromOutcomes(outcomes: List<RepoOutcome>): Release? {
        if (outcomes.isEmpty()) return null
        outcomes.firstOrNull { it.release != null }?.let { return it.release }
        val firstFailure = outcomes.first().failure ?: return null
        val failures = outcomes.mapNotNull { it.failure }
        throw failures.firstOrNull(::isRateLimitFailure) ?: firstFailure
    }

    /**
     * 纯选择逻辑：忽略没有 release 的仓库；候选按版本号比较（tag 解析不了比构建时间），
     * 版本相同优先 [preferredRepo]；所有仓库都失败才抛错。
     */
    internal fun selectRelease(
        outcomes: List<RepoOutcome>,
        preferredRepo: String = DEFAULT_REPO,
    ): Release? {
        if (outcomes.isEmpty()) return null
        if (outcomes.all { it.failure != null }) throw outcomes.first().failure!!
        var bestRepo: String? = null
        var bestRelease: Release? = null
        for (outcome in outcomes) {
            val release = outcome.release ?: continue
            val current = bestRelease
            if (current == null) {
                bestRepo = outcome.repo
                bestRelease = release
                continue
            }
            val cmp = compareReleaseVersion(release, current)
            if (cmp > 0 || (cmp == 0 && outcome.repo == preferredRepo && bestRepo != preferredRepo)) {
                bestRepo = outcome.repo
                bestRelease = release
            }
        }
        return bestRelease
    }

    private fun compareReleaseVersion(a: Release, b: Release): Int {
        val va = parseVersionTag(a.tag)
        val vb = parseVersionTag(b.tag)
        if (va != null && vb != null) {
            for (i in 0 until 3) if (va[i] != vb[i]) return va[i].compareTo(vb[i])
            return 0
        }
        return a.buildTime.compareTo(b.buildTime)
    }

    /**
     * 从发布列表里挑最新的一个：跳过草稿、跳过没有 APK 的，按构建时间取最大。
     * 预览版（pre-release）也算——这是自家仓库，晚发出来的就是更新的。
     */
    internal fun pickNewest(releases: List<ApiRelease>): ApiRelease? = releases
        .asSequence()
        .filter { !it.draft }
        .filter { pickApkAsset(it) != null }
        .maxByOrNull { parseBuildTime(it.tag_name, it.body, it.publishedAt) }

    /** 优先取 universal：一个包能覆盖所有 ABIs，省得装错了架构。 */
    internal fun pickApkAsset(release: ApiRelease): ApiAsset? {
        val apks = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        return apks.firstOrNull { it.name.contains("-universal", ignoreCase = true) } ?: apks.firstOrNull()
    }

    /**
     * 构建时间依次取：tag 里的 `build-<epoch>` → 发布说明里的 `BUILD_TIME: <epoch>` →
     * 发布时间兜底。正式版 tag 现在是 `vX.Y.Z`，不带时间；如果不看 BUILD_TIME，
     * 发布时间一定晚于本包的 COMMIT_TIME，会让「已是最新」被判成「有新版本」，
     * 反复弹同一个版本升级（12-15 同版安装就是这样来的）。
     */
    internal fun parseBuildTime(tag: String, body: String, publishedAt: String): Long {
        tag.removePrefix("build-").toLongOrNull()?.let { return it }
        Regex("(?im)^\\s*BUILD_TIME\\s*:\\s*(\\d{9,11})\\s*$").find(body)?.groupValues?.get(1)?.toLongOrNull()?.let { return it }
        return runCatching {
            java.time.Instant.parse(publishedAt).epochSecond
        }.getOrDefault(0L)
    }

    /** 发布说明里写一行 `SHA256: <hex>` 就能做完整性校验。 */
    internal fun parseSha256(body: String): String? = Regex("(?im)^\\s*SHA256\\s*:\\s*([0-9a-f]{64})\\s*$")
        .find(body)?.groupValues?.get(1)?.lowercase()

    /**
     * tag 能解析成 `vX.Y.Z` / `X.Y.Z` 时直接比版本号：相等（或更低）一律不算新，
     * 避免同一个版本被反复提示升级；解析不了的老 tag 再退回构建时间比较。
     */
    fun isNewer(release: Release): Boolean = isNewer(release, BuildConfig.RAW_VERSION_NAME, currentBuildTime())

    internal fun isNewer(release: Release, currentVersionName: String, currentBuildTime: Long): Boolean {
        val target = parseVersionTag(release.tag)
        val current = parseVersionTag(currentVersionName)
        if (target != null && current != null) {
            for (i in 0 until 3) {
                if (target[i] != current[i]) return target[i] > current[i]
            }
            return false
        }
        return release.buildTime > currentBuildTime
    }

    /** 提取 `v1.2.3` / `1.2.3-SNAPSHOT` 里的三段数字。 */
    internal fun parseVersionTag(text: String): List<Int>? {
        val m = Regex("(?i)^\\s*v?(\\d+)\\.(\\d+)\\.(\\d+)").find(text) ?: return null
        return listOf(m.groupValues[1], m.groupValues[2], m.groupValues[3]).map { it.toInt() }
    }

    /** 下载到 cacheDir/update/update.apk，支持进度回调与取消（协程取消即可）。 */
    suspend fun download(
        context: Context,
        release: Release,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        requireManualUpdateUrl(release.apkUrl, com.hippo.ehviewer.Settings.updateRepo.value)
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        val target = File(dir, "update.apk")
        if (target.exists()) target.delete()
        val request = Request.Builder()
            .url(release.apkUrl)
            .header("User-Agent", "EhViewer-Update/${BuildConfig.COMMIT_SHA}")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw gitHubDownloadFailure(
                    status = response.code,
                    retryAfter = response.header("Retry-After"),
                    rateLimitReset = response.header("X-RateLimit-Reset"),
                    nowEpochSeconds = Clock.System.now().epochSeconds,
                )
            }
            val total = response.body.contentLength().takeIf { it > 0 } ?: release.apkSize
            response.body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastReport = 0L
                    while (true) {
                        // 协程取消后要立刻停：否则 OkHttp 的阻塞读会继续下完整包
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReport > 512 * 1024 || downloaded == total) {
                            lastReport = downloaded
                            onProgress(downloaded, total)
                        }
                    }
                    onProgress(downloaded, total)
                }
            }
        }
        AppLog.i(TAG, "downloaded ${target.length()} bytes -> ${target.absolutePath}")
        target
    }

    /**
     * 大小 + sha256 双校验。sha256 缺失一律拒装（不能退回只比大小）；
     * 纯逻辑放在 [checkIntegrity]，便于单测覆盖「缺摘要 / 大小不符 / 摘要不符 / 通过」。
     */
    suspend fun verify(file: File, release: Release): Boolean = withContext(Dispatchers.IO) {
        if (!file.isFile || file.length() <= 0) return@withContext false
        var actualComputed: String? = null
        val ok = checkIntegrity(
            fileSize = file.length(),
            expectedSize = release.apkSize,
            expectedSha256 = release.sha256,
            actualSha256 = { actualComputed ?: sha256(file).also { actualComputed = it } },
        )
        if (!ok) {
            AppLog.w(
                TAG,
                "verify failed: size=${file.length()}/${release.apkSize} sha256=${release.sha256 ?: "missing"}",
            )
        }
        ok
    }

    internal fun checkIntegrity(
        fileSize: Long,
        expectedSize: Long,
        expectedSha256: String?,
        actualSha256: () -> String,
    ): Boolean {
        if (fileSize <= 0) return false
        if (expectedSize <= 0) return false
        if (fileSize != expectedSize) return false
        val expected = expectedSha256?.lowercase() ?: return false
        if (!Regex("[0-9a-f]{64}").matches(expected)) return false
        return actualSha256() == expected
    }

    /** 安装包的包名、版本号、签名证书摘要。 */
    data class ApkIdentity(
        val packageName: String,
        val versionCode: Long,
        val signerDigests: Set<String>,
    )

    enum class IdentityCheck { Ok, PackageMismatch, VersionNotNewer, SignerMismatch }

    internal fun checkApkIdentity(candidate: ApkIdentity?, current: ApkIdentity): IdentityCheck {
        if (candidate == null) return IdentityCheck.PackageMismatch
        if (candidate.packageName != current.packageName) return IdentityCheck.PackageMismatch
        if (candidate.versionCode <= current.versionCode) return IdentityCheck.VersionNotNewer
        if (candidate.signerDigests.isEmpty() || candidate.signerDigests != current.signerDigests) {
            return IdentityCheck.SignerMismatch
        }
        return IdentityCheck.Ok
    }

    /**
     * 下载完成后、交给系统安装器前的最后一道闸：下载包必须
     * ①包名等于本应用 ②versionCode 大于当前已安装版本（防降级/同版重装）
     * ③签名证书摘要与已安装应用一致。任何一项不满足都拒装。
     */
    fun verifyApkIdentity(context: Context, apk: File): IdentityCheck = try {
        val pm = context.packageManager
        val currentInfo = pm.getPackageInfoWithSigning(context.packageName)
        val candidateInfo = pm.getArchiveInfoWithSigning(apk.absolutePath)
        val current = ApkIdentity(currentInfo.packageName, currentInfo.longVersionCode, currentInfo.signerDigests())
        val candidate = candidateInfo?.let { ApkIdentity(it.packageName, it.longVersionCode, it.signerDigests()) }
        checkApkIdentity(candidate, current)
    } catch (e: Exception) {
        AppLog.w(TAG, "apk identity check failed: ${e.message}")
        IdentityCheck.PackageMismatch
    }

    private fun PackageManager.getPackageInfoWithSigning(packageName: String): PackageInfo {
        val flags = signingFlags()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            getPackageInfo(packageName, flags)
        }
    }

    private fun PackageManager.getArchiveInfoWithSigning(path: String): PackageInfo? {
        val flags = signingFlags()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            getPackageArchiveInfo(path, flags)
        }
    }

    private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.signerDigests(): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            signingInfo?.apkContentsSigners
        } else {
            signatures
        }
        return sigs.orEmpty().map { certDigest(it.toByteArray()) }.toSet()
    }

    private fun certDigest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 交给系统安装器；用户第一次需要允许「安装未知应用」。 */
    // 有没有拿到「安装未知应用」的授权。没有授权直接 startActivity 装 APK，
    // 系统只会甩一句「没有权限安装」（还不跳转），所以调用方必须先问这一句。
    fun canInstallPackages(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    // 打开本应用的「安装未知应用」授权页。有的 ROM 把这一页藏起来了（或直接没有），
    // 所以再退一步到应用详情，至少让用户能自己找到权限入口。
    fun openInstallPermission(context: Context) {
        val pkgUri = "package:${context.packageName}".toUri()
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri))
            }
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
        }
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
    }

    fun install(context: Context, apk: File) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
