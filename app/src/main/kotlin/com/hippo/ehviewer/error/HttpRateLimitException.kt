package com.hippo.ehviewer.error

import com.ehviewer.core.source.RetryAfterProvider
import java.io.IOException

/**
 * 非 core 源/更新通道的限流异常：保留原始错误文案，并附带可解析的等待秒数。
 *
 * [retryAfterSeconds] 单位秒；`null` 表示错误里没有可用的等待时间。
 */
class HttpRateLimitException(
    override val retryAfterSeconds: Long?,
    message: String,
) : IOException(message), RetryAfterProvider
