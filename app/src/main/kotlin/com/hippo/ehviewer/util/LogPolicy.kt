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

    /** Logcat 输出只受普通日志开关（log_enabled）控制。 */
    fun logcatAllowed(logEnabled: Boolean): Boolean = logEnabled

    /** 崩溃诊断（应用内 crash 文件、外部 crash 文件及 OOM hprof）只受 save_crash_log 控制。 */
    fun crashLogAllowed(saveCrashLog: Boolean): Boolean = saveCrashLog

    /** 外部 crash 文件与内部 crash 文件同口径：只看 save_crash_log，不与 log_enabled 连坐。 */
    fun externalCrashAllowed(saveCrashLog: Boolean): Boolean = crashLogAllowed(saveCrashLog)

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
