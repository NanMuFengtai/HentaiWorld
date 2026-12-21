package com.hippo.ehviewer.ui.common

import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper
import java.util.concurrent.atomic.AtomicLong

private val nextUiErrorToken = AtomicLong(0L)

/**
 * 页面/ViewModel 保存的网络错误：保留给用户看的原文，同时带上数据层分类出的限流信息。
 * [retryAfterSeconds] 来自 `ErrorClassification.retryAfterSeconds`（源给出的精确秒数，未知为 null）；
 * [rateLimited] 标记这次失败是否属于限流，用于区分「限流但无秒数」与普通错误。
 * [token] 每次新建错误都不同（`copy` 会保留），供倒计时/门禁识别「连续两次同秒数的新限流」。
 */
data class UiError(
    val message: String,
    val rateLimited: Boolean = false,
    val retryAfterSeconds: Long? = null,
    val token: Long = nextUiErrorToken.incrementAndGet(),
)

/** 异常 → [UiError]：只在这里分类一次，保留限流类别与等待秒数。 */
fun Throwable.toUiError(
    message: String,
    context: ErrorContext = ErrorContext.GENERAL,
): UiError {
    val classification = ErrorMapper.classify(this, context)
    return UiError(
        message = message,
        rateLimited = classification.kind == ErrorKind.RATE_LIMITED,
        retryAfterSeconds = classification.retryAfterSeconds,
    )
}
