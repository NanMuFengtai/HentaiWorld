package tachiyomi.data.release

import com.hippo.ehviewer.util.AppConfig
import java.net.URI
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Contains information about the latest release from GitHub.
 */
@Serializable
data class GithubRelease(
    @SerialName("tag_name") val version: String,
    @SerialName("body") val info: String? = null,
    @SerialName("html_url") val releaseLink: String,
    @SerialName("assets") val assets: List<GitHubAssets>,
    @SerialName("draft") val draft: Boolean = false,
    @SerialName("prerelease") val prerelease: Boolean = false,
) {
    fun getDownloadLink(repository: String, matches: (String) -> Boolean = AppConfig::matchVariant): String {
        val apks = assets.filter { it.name.endsWith(".apk") && !it.name.contains("marshmallow", true) }
        val asset = apks.find { matches(it.name) }
            ?: apks.find { it.name.endsWith("-universal.apk") }
            // 自家正式发布只挂一个通用包，命名是 HentaiWorld-<版本>-<versionCode>.apk，
            // 不带 ABI 也没有 -universal 后缀；只有「唯一一个、且名字里不含任何 ABI」时才认它。
            // 多包发布仍然必须命中 ABI 或 -universal，不会瞎选一个架构装错。
            ?: apks.singleOrNull()?.takeIf { apk ->
                listOf("arm64-v8a", "armeabi-v7a", "x86_64", "armeabi", "x86").none { apk.name.contains(it, ignoreCase = true) }
            }
        requireNotNull(asset) { "No compatible APK is available" }
        requirePublicApk(asset.downloadUrl, repository)
        val uri = URI(asset.downloadUrl)
        require(uri.path.substringAfterLast('/') == asset.name && uri.path.substringBeforeLast('/').substringAfterLast('/') == version) { "APK asset does not match its release" }
        return asset.downloadUrl
    }
}

fun requirePublicApk(url: String, repository: String) {
    requirePublicApk(url, listOf(repository))
}

/** 同上，但允许 [repositories] 中任意一个仓库；域名、协议、路径、附件后缀仍严格校验。 */
fun requirePublicApk(url: String, repositories: Collection<String>) {
    require(repositories.isNotEmpty()) { "Invalid repository" }
    require(repositories.all { REPOSITORY_PATTERN.matches(it) }) { "Invalid repository" }
    val uri = URI(url)
    require(
        uri.scheme == "https" && uri.host == "github.com" && uri.userInfo == null && uri.port == -1 && uri.query == null && uri.fragment == null &&
            uri.path.endsWith(".apk") && uri.normalize() == uri &&
            repositories.any { uri.path.startsWith("/$it/releases/download/") },
    ) { "Expected a public APK from this GitHub repository" }
}

private val REPOSITORY_PATTERN = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")

/**
 * Assets class containing download url.
 */
@Serializable
data class GitHubAssets(@SerialName("browser_download_url") val downloadUrl: String, val name: String)
