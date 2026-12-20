package com.hippo.ehviewer.util

import java.net.URI
import java.security.MessageDigest

/**
 * 日志开关判定与脱敏纯函数。
 *
 * 日志里不直接写搜索词、URL 路径/查询参数、账号或凭据：搜索词只留长度+短哈希，
 * URL/SAF URI 只留来源（scheme://host 或 content authority），够排查又不回显内容。
 */
internal object LogPolicy {
    fun active(ready: Boolean, enabled: Boolean): Boolean = ready && enabled

    /** 全局 Logcat 输出：日志总开关为一级，save_crash_log 为原有二级开关。 */
    fun logcatAllowed(logEnabled: Boolean, saveCrashLog: Boolean): Boolean = logEnabled && saveCrashLog

    /** 未捕获异常写外部 crash 文件：同样必须先通过日志总开关。 */
    fun externalCrashAllowed(logEnabled: Boolean, saveCrashLog: Boolean): Boolean = logEnabled && saveCrashLog

    fun digest(value: String): String {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
        val short = hash.take(4).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        return "len=${value.length},sha=$short"
    }

    /**
     * 只保留 scheme://authority（authority 去掉 userinfo）；路径、查询、fragment 全部丢弃。
     * 解析失败只给长度，不回显原文。
     */
    fun originOf(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return "(none)"
        return runCatching {
            val uri = URI(text)
            val scheme = uri.scheme?.lowercase()
            if (scheme.isNullOrBlank()) return@runCatching "(invalid,len=${text.length})"
            val authority = uri.rawAuthority?.substringAfterLast('@').orEmpty()
            if (authority.isBlank()) "$scheme://(no-host)" else "$scheme://$authority"
        }.getOrDefault("(invalid,len=${text.length})")
    }
}
