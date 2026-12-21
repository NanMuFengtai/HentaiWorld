package com.ehviewer.core.source

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * 异常/错误对象可携带的限流等待秒数。
 *
 * 单位：秒；`null` 表示服务端没有给出可解析的等待时间，由调用方自行决定兜底。
 */
interface RetryAfterProvider {
    val retryAfterSeconds: Long?
}

/**
 * 限流等待秒数的统一解析（纯函数，主机可单测）。
 *
 * 口径：
 * - 返回值单位都是秒，非负；解析失败/非法/溢出返回 `null`。
 * - `Retry-After` 支持非负整数秒和 HTTP-date（IMF-fixdate / RFC 1123，及 asctime）；
 *   HTTP-date 已经过去或正好等于当前时间返回 `0`。
 * - `X-RateLimit-Reset` 是 UTC epoch 秒，按 `max(0, reset - now)` 换算剩余秒数。
 * - 请求头优先级：`Retry-After` > `X-RateLimit-Reset`；`Retry-After` 存在但非法时再看 reset。
 * - E-Hentai 的封禁文本只解析 `expires in` 后面的连续天/小时/分钟/秒组合，
 *   不会把正文其它位置的数字当等待时长；文本里没有时长返回 `null`。
 */
object RateLimit {
    private val integerSeconds = Regex("""^\d+$""")
    private val imfFixdate = Regex(
        """^[A-Za-z]{3},\s+(\d{1,2})\s+([A-Za-z]{3})\s+(\d{4})\s+(\d{2}):(\d{2}):(\d{2})\s+GMT$""",
        RegexOption.IGNORE_CASE,
    )
    private val asctimeDate = Regex(
        """^[A-Za-z]{3}\s+([A-Za-z]{3})\s+(\d{1,2})\s+(\d{2}):(\d{2}):(\d{2})\s+(\d{4})$""",
        RegexOption.IGNORE_CASE,
    )
    private val monthNumbers = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )
    private val ehentaiBanPattern = Regex(
        """(?:temporarily\s+banned|IP\s+address\s+has\s+been\s+(?:temporarily\s+)?banned|""" +
            """IP\s+has\s+been\s+(?:temporarily\s+)?banned|ban\s+expires\s+in|\bIP\s+banned\b|IP\s*被封禁|IP\s*被封鎖)""",
        RegexOption.IGNORE_CASE,
    )
    private val expiresInPattern = Regex("""(?:\bban\s+)?(?:\bwill\s+)?\bexpires?\s+in\s+""", RegexOption.IGNORE_CASE)
    private val durationToken = Regex("""(\d+)\s*(days?|hours?|minutes?|seconds?)\b""", RegexOption.IGNORE_CASE)
    private val andToken = Regex("""and\b""", RegexOption.IGNORE_CASE)

    /** 解析 `Retry-After` 头/等价文本。`nowEpochSeconds` 仅用于 HTTP-date 形式。 */
    fun parseRetryAfter(value: String?, nowEpochSeconds: Long): Long? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (integerSeconds.matches(text)) return text.toLongOrNull()
        val epoch = parseHttpDateEpochSeconds(text) ?: return null
        return (epoch - nowEpochSeconds).coerceAtLeast(0L)
    }

    /** 解析 `X-RateLimit-Reset`（UTC epoch 秒），返回剩余秒数；过去/现在返回 0。 */
    fun parseRateLimitReset(value: String?, nowEpochSeconds: Long): Long? {
        val text = value?.trim().orEmpty()
        if (!integerSeconds.matches(text)) return null
        val reset = text.toLongOrNull() ?: return null
        return (reset - nowEpochSeconds).coerceAtLeast(0L)
    }

    /** 两个头的优先级解析：`Retry-After` 优先，其次 `X-RateLimit-Reset`。 */
    fun parseHeaders(retryAfter: String?, rateLimitReset: String?, nowEpochSeconds: Long): Long? = parseRetryAfter(retryAfter, nowEpochSeconds) ?: parseRateLimitReset(rateLimitReset, nowEpochSeconds)

    /** 大小写不敏感地从响应头 Map 里读取并解析。 */
    fun parseHeaders(headers: Map<String, String>, nowEpochSeconds: Long): Long? = parseHeaders(
        retryAfter = header(headers, "retry-after"),
        rateLimitReset = header(headers, "x-ratelimit-reset"),
        nowEpochSeconds = nowEpochSeconds,
    )

    /** 是否是 E-Hentai 的 IP 封禁/限流文本（无时长也算，由调用方取 null 兜底）。 */
    fun isEhentaiBanMessage(text: String?): Boolean = !text.isNullOrBlank() && ehentaiBanPattern.containsMatchIn(text)

    /** 从 E-Hentai 的 `... ban expires in 12 hours and 59 minutes` 文本解析剩余秒数；无时长返回 null。 */
    fun parseEhentaiBanSeconds(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val marker = expiresInPattern.find(text) ?: return null
        var pos = marker.range.last + 1
        var total = 0L
        var tokens = 0
        while (pos < text.length) {
            while (pos < text.length && (text[pos].isWhitespace() || text[pos] == ',')) pos++
            val and = andToken.find(text, pos)
            if (and != null && and.range.first == pos) {
                pos = and.range.last + 1
                continue
            }
            val match = durationToken.find(text, pos) ?: break
            if (match.range.first != pos) break
            val amount = match.groupValues[1].toLongOrNull() ?: return null
            val unitSeconds = when {
                match.groupValues[2].startsWith("day", ignoreCase = true) -> 86_400L
                match.groupValues[2].startsWith("hour", ignoreCase = true) -> 3_600L
                match.groupValues[2].startsWith("minute", ignoreCase = true) -> 60L
                else -> 1L
            }
            if (amount > (Long.MAX_VALUE - total) / unitSeconds) return null
            total += amount * unitSeconds
            tokens++
            pos = match.range.last + 1
        }
        return if (tokens > 0) total else null
    }

    private fun header(headers: Map<String, String>, name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private fun parseHttpDateEpochSeconds(text: String): Long? {
        imfFixdate.matchEntire(text)?.let { match ->
            val g = match.groupValues
            return epochSeconds(
                year = g[3],
                month = g[2],
                day = g[1],
                hour = g[4],
                minute = g[5],
                second = g[6],
            )
        }
        asctimeDate.matchEntire(text)?.let { match ->
            val g = match.groupValues
            return epochSeconds(
                year = g[6],
                month = g[1],
                day = g[2],
                hour = g[3],
                minute = g[4],
                second = g[5],
            )
        }
        return null
    }

    private fun epochSeconds(
        year: String,
        month: String,
        day: String,
        hour: String,
        minute: String,
        second: String,
    ): Long? {
        val y = year.toIntOrNull() ?: return null
        val mo = monthNumbers[month.lowercase()] ?: return null
        val d = day.toIntOrNull() ?: return null
        val h = hour.toIntOrNull() ?: return null
        val mi = minute.toIntOrNull() ?: return null
        val s = second.toIntOrNull() ?: return null
        if (y !in 1970..9999 || h !in 0..23 || mi !in 0..59 || s !in 0..59) return null
        return runCatching {
            LocalDateTime(
                year = y,
                monthNumber = mo,
                dayOfMonth = d,
                hour = h,
                minute = mi,
                second = s,
            ).toInstant(TimeZone.UTC).toEpochMilliseconds() / 1000
        }.getOrNull()
    }
}
