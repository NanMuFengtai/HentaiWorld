package com.hippo.ehviewer.sync

/**
 * WebDAV 地址的规范化与「这不像 WebDAV 端点」的识别。
 *
 * 普通用户最容易错的一步：把浏览器里打开的网页地址填进来（`https://cloud.example.com/apps/files`、
 * `https://dav.jianguoyun.com/index.php`），服务端回 405/404，而错误提示只说「连接失败」。
 * 这里把这些形态认出来，在填的时候就说清楚。
 *
 * 抽成纯函数是因为这几条规则最容易被「顺手改一下」改坏，而且每条都对应一种真实服务端行为。
 */
object DavAddress {
    /**
     * 向导里那句「只收 https」的说明。
     *
     * 放常量而不是直接写在 Composable 里：这条和 [examples] 是一对契约
     * （示例全 https + 明说不收 http），单测要能一起锁住，别哪天又被谁改回 http 示例。
     */
    const val HTTPS_ONLY_NOTE: String =
        "正式版只接受 https（安全策略禁止明文流量）。局域网只能走 http 的，请在服务端启用 https 后再填地址。"

    /**
     * 常见服务的地址形态，给输入框做占位与示例。
     *
     * **全部是 https**：正式包 `cleartextTrafficPermitted=false`，填 http 一定连不上。
     * 以前这里写的是 `http://192.168.1.10:8080/dav`，用户照抄 → 拿到一段平台原文
     * 「CLEARTEXT communication … not permitted」，还以为是网络坏了（1.0.108 实测）。
     * 群晖的 https WebDAV 默认端口是 5006（5005 是 http），所以示例给了 5006。
     */
    val examples: List<Pair<String, String>> = listOf(
        "Nextcloud / ownCloud" to "https://example.com/remote.php/dav/files/用户名",
        "群晖 WebDAV Server" to "https://example.com:5006/",
        "坚果云" to "https://dav.jianguoyun.com/dav/",
        "本地 / 其他 WebDAV" to "https://192.168.1.10:5006/dav",
    )

    /**
     * 规范化：
     * - 去首尾空白
     * - 没写协议就补 `https://`
     * - 去掉末尾多余的 `/`（`http://host/` → `http://host`）
     * - 中间的连续斜杠不合并（有些服务端把双斜杠当不同路径）
     */
    fun normalize(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = when {
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains("://") -> trimmed // 其它协议原样交给服务端去报错
            else -> "https://$trimmed"
        }
        return withScheme.trimEnd('/')
    }

    /**
     * 看起来不像 WebDAV 端点时返回一句人话，像就返回 null。
     *
     * 判断只做「网页入口」这一类：真正的 WebDAV 地址可能五花八门（尤其是自建），
     * 宁可漏判也不要误伤——误伤会挡住能用的人。
     */
    fun looksLikeWebPage(input: String): String? {
        val url = normalize(input).lowercase()
        if (url.isEmpty()) return null

        // 网页前端/管理入口
        val webPaths = listOf(
            "/apps/",
            "/index.php",
            "/login",
            "/webdav", // 坚果云的网页入口是 dav.jianguoyun.com/index.php，但 /webdav 也常见
            "/ui/",
            "/web/",
        )
        // remote.php/dav 是 Nextcloud 的**正确**端点，别把它当成网页入口
        val isNextcloudDav = url.contains("/remote.php/dav")
        val hit = webPaths.firstOrNull { it in url && !(isNextcloudDav && it == "/webdav") }
        if (hit != null) {
            return "这个地址看起来是网页入口（含「$hit」）。WebDAV 要填端点地址，" +
                "比如 Nextcloud 是 /remote.php/dav/files/用户名，群晖是带端口的那条。"
        }

        // 指向一个具体文件
        if (url.endsWith(".html") || url.endsWith(".htm") || url.endsWith(".php")) {
            return "这个地址指向一个网页文件。WebDAV 要填目录端点，不是某个页面。"
        }
        return null
    }

    /** 第一步行不行下一步：至少得是个像样的 http(s) 地址。 */
    fun validateForStep(input: String): String? {
        val url = normalize(input)
        if (url.isEmpty()) return "请先填写服务器地址"
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return "只支持 http:// 或 https:// 地址"
        }
        if (url.substringAfter("://").isBlank()) return "地址不完整，缺主机名"
        looksLikeWebPage(url)?.let { return it }
        return null
    }
}
