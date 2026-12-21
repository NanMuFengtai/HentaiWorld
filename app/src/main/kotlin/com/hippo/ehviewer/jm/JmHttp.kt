package com.hippo.ehviewer.jm

import com.ehviewer.core.source.RateLimit
import com.hippo.ehviewer.error.HttpRateLimitException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 禁漫专用的小 HTTP 客户端。
 *
 * 不走应用全局的 ktor/Cronet：那套在代理下会遇到「Content-Length mismatch」
 * （代理把 gzip 解压了但保留了长度），而且禁漫接口本身也更适合用 OkHttp 直连，
 * 解压、重定向都交给它自己处理。
 */
object JmHttp {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** 一次请求的结果：状态码、body、Set-Cookie 原样带回来。 */
    class Result(
        val code: Int,
        val body: ByteArray,
        val setCookies: List<String>,
        val headers: Map<String, String> = emptyMap(),
    )

    fun getText(url: String, headers: Map<String, String>): String = getBytes(url, headers).toString(Charsets.UTF_8)

    fun getBytes(url: String, headers: Map<String, String>): ByteArray {
        val result = request(url, headers)
        if (result.code !in 200..299) throw errorFor(result)
        return result.body
    }

    /** GET（form 为 null）或 POST 表单；状态码不抛异常，登录、收藏这类要看 body 判断成败。 */
    fun request(
        url: String,
        headers: Map<String, String>,
        form: Map<String, String>? = null,
    ): Result {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        if (form == null) {
            builder.get()
        } else {
            val body = FormBody.Builder()
            form.forEach { (k, v) -> body.add(k, v) }
            builder.post(body.build())
        }
        client.newCall(builder.build()).execute().use { response ->
            val mapped = buildMap {
                response.headers.names().forEach { name ->
                    put(name.lowercase(), response.header(name).orEmpty())
                }
            }
            return Result(
                code = response.code,
                body = response.body.bytes(),
                setCookies = response.headers("Set-Cookie"),
                headers = mapped,
            )
        }
    }

    /** 429 尽量带 `Retry-After` / `X-RateLimit-Reset` 的等待秒数；其它状态保持原 IOException。 */
    internal fun errorFor(
        result: Result,
        nowEpochSeconds: Long = Clock.System.now().toEpochMilliseconds() / 1000,
    ): IOException {
        if (result.code == 429) {
            return HttpRateLimitException(
                retryAfterSeconds = RateLimit.parseHeaders(result.headers, nowEpochSeconds),
                message = "HTTP 429",
            )
        }
        return IOException("HTTP ${result.code}")
    }
}
