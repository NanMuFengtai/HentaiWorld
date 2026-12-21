package com.hippo.ehviewer.sync

import android.database.SQLException
import androidx.work.Data
import com.ehviewer.core.sync.DavException
import java.io.IOException
import kotlinx.serialization.SerializationException

/**
 * WebDAV 同步失败的稳定原因。
 *
 * 只带错误码与 HTTP 状态码：不含用户填写的地址、账号、密码、令牌、标题/正文、同步数据或异常原文。
 * Worker 的 outputData、设置页展示、自动同步通知共用同一份结构，避免两处判断与文案漂移。
 */
data class SyncFailure(
    val code: Code,
    val httpStatus: Int? = null,
) {
    /** 稳定错误码：只在末尾追加新值，别改名/复用；改名前要兼容旧 outputData/持久化值。 */
    enum class Code {
        CONFIG_EMPTY_URL,
        CONFIG_MISSING_PASSWORD,
        CONFIG_INVALID_URL,
        AUTH_FAILED,
        NOT_FOUND,
        METHOD_NOT_ALLOWED,
        CONFLICT,
        LOCKED,
        INSUFFICIENT_STORAGE,
        RATE_LIMITED,
        SERVER_ERROR,
        NETWORK_ERROR,
        PROTOCOL_ERROR,
        UPLOAD_VERIFY_FAILED,
        REMOTE_LOG_SIZE_MISMATCH,
        REMOTE_LOG_CORRUPT,
        LOCAL_IO,
        LOCAL_DB,
        LOCAL_PARSE,
        UNKNOWN,
    }

    /** 持久化到设置里的紧凑形式：`CODE` 或 `CODE|httpStatus`。 */
    fun encode(): String = if (httpStatus == null) code.name else "${code.name}|$httpStatus"

    fun toData(): Data = Data.Builder()
        .putString(KEY_CODE, code.name)
        .apply { httpStatus?.let { putInt(KEY_HTTP_STATUS, it) } }
        .build()

    /** 给人看的失败原因（不含「同步失败：」前缀）。 */
    fun describe(): String {
        val http = httpStatus?.let { "（HTTP $it）" } ?: ""
        return when (code) {
            Code.CONFIG_EMPTY_URL -> "请先填写 WebDAV 服务器地址"
            Code.CONFIG_MISSING_PASSWORD -> "密码没有保存成功，请重新填写"
            Code.CONFIG_INVALID_URL -> "服务器地址必须以 http:// 或 https:// 开头"
            Code.AUTH_FAILED -> "认证失败$http：检查用户名、密码或访问令牌，以及目录权限"
            Code.NOT_FOUND -> "找不到远端目录或文件$http：检查服务器地址、根目录，或先在服务端建好目录"
            Code.METHOD_NOT_ALLOWED -> "服务器不支持 WebDAV 请求$http：这个地址可能不是 WebDAV 目录"
            Code.CONFLICT -> "父目录不存在$http：检查服务器地址与根目录层级，或先在服务端建好目录"
            Code.LOCKED -> "远端文件被其他客户端锁定$http：等那边的写入结束后再试"
            Code.INSUFFICIENT_STORAGE -> "服务器空间不足$http：清理远端空间或换一个目录"
            Code.RATE_LIMITED -> "服务端限流$http：稍后再试"
            Code.SERVER_ERROR -> "服务端出错$http：稍后再试"
            Code.NETWORK_ERROR -> "网络请求失败：检查网络、代理或服务器地址后重试"
            Code.PROTOCOL_ERROR -> "同步协议错误：已中止，本地与远端数据均保留"
            Code.UPLOAD_VERIFY_FAILED -> "上传后校验不一致：服务端可能截断了文件，请检查远端存储后重试"
            Code.REMOTE_LOG_SIZE_MISMATCH -> "远端日志大小与服务器声明不一致：已中止写入，保留远端与本地数据"
            Code.REMOTE_LOG_CORRUPT -> "远端日志损坏（有无法解析的行）：已中止写入，保留远端与本地数据"
            Code.LOCAL_IO -> "读取或写入本地同步文件失败：检查设备存储空间与权限"
            Code.LOCAL_DB -> "读取本地数据库失败：稍后重试"
            Code.LOCAL_PARSE -> "本地同步数据解析失败：已中止，未改动远端"
            Code.UNKNOWN -> "发生未知错误：稍后重试，或点「测试连接」查看诊断"
        }
    }

    companion object {
        const val KEY_CODE = "sync_failure_code"
        const val KEY_HTTP_STATUS = "sync_failure_http_status"

        fun parse(raw: String?): SyncFailure? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split('|')
            if (parts.size > 2) return null
            val code = Code.entries.firstOrNull { it.name == parts[0] } ?: return null
            val http = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 100..599 }
            return SyncFailure(code, http)
        }

        fun fromData(data: Data?): SyncFailure? {
            if (data == null) return null
            val codeName = runCatching { data.getString(KEY_CODE) }.getOrNull() ?: return null
            val code = Code.entries.firstOrNull { it.name == codeName } ?: return null
            val http = runCatching { data.getInt(KEY_HTTP_STATUS, 0) }.getOrNull()?.takeIf { it in 100..599 }
            return SyncFailure(code, http)
        }

        /** 本次 outputData 优先；旧版本 Worker 没写 outputData 时回退本机保存的上次失败。 */
        fun resolve(outputData: Data?, persisted: String?): SyncFailure? = fromData(outputData) ?: parse(persisted)

        /**
         * 把 Worker 捕获的异常收成稳定的展示原因，并决定是否让 WorkManager 自动重试。
         *
         * 重试策略与原 Worker 保持一致并收紧：
         * - 网络/5xx/限流：可重试（与原 `DavException.retriable`/旧逻辑一致）；
         * - 配置错误、401/403、404/405/409/423/507、协议/损坏/大小不一致、本地读写与解析失败：不重试，直接失败给原因；
         * - 其它未知异常：保留旧的「非 IllegalArgument/IllegalState 就重试」行为；Error 不重试。
         */
        fun classify(error: Throwable): ClassifiedSyncFailure {
            if (error is SyncConfigException) {
                return ClassifiedSyncFailure(SyncFailure(error.code), retriable = false)
            }
            if (error is DavException) {
                val status = error.status?.takeIf { it in 100..599 }
                val failure = when (error.kind) {
                    DavException.Kind.UNAUTHORIZED -> SyncFailure(Code.AUTH_FAILED, status)
                    DavException.Kind.NOT_FOUND -> SyncFailure(Code.NOT_FOUND, status)
                    DavException.Kind.CONFLICT -> SyncFailure(Code.CONFLICT, status)
                    DavException.Kind.METHOD_NOT_ALLOWED -> SyncFailure(Code.METHOD_NOT_ALLOWED, status)
                    DavException.Kind.LOCKED -> SyncFailure(Code.LOCKED, status)
                    DavException.Kind.INSUFFICIENT_STORAGE -> SyncFailure(Code.INSUFFICIENT_STORAGE, status)
                    DavException.Kind.RATE_LIMITED -> SyncFailure(Code.RATE_LIMITED, status)
                    DavException.Kind.SERVER -> SyncFailure(Code.SERVER_ERROR, status)
                    DavException.Kind.NETWORK -> SyncFailure(Code.NETWORK_ERROR)
                    DavException.Kind.PROTOCOL -> when (error.detail) {
                        DavException.Detail.REMOTE_LOG_SIZE_MISMATCH -> SyncFailure(Code.REMOTE_LOG_SIZE_MISMATCH)
                        DavException.Detail.REMOTE_LOG_CORRUPT -> SyncFailure(Code.REMOTE_LOG_CORRUPT)
                        DavException.Detail.UPLOAD_VERIFY_MISMATCH -> SyncFailure(Code.UPLOAD_VERIFY_FAILED)
                        else -> SyncFailure(Code.PROTOCOL_ERROR, status)
                    }
                }
                return ClassifiedSyncFailure(failure, retriable = error.retriable)
            }
            return when (error) {
                is SerializationException -> ClassifiedSyncFailure(SyncFailure(Code.LOCAL_PARSE), retriable = false)
                is IOException -> ClassifiedSyncFailure(SyncFailure(Code.LOCAL_IO), retriable = false)
                is SQLException -> ClassifiedSyncFailure(SyncFailure(Code.LOCAL_DB), retriable = false)
                else -> ClassifiedSyncFailure(
                    SyncFailure(Code.UNKNOWN),
                    retriable = error !is IllegalArgumentException && error !is IllegalStateException && error !is Error,
                )
            }
        }
    }
}

/** 一次分类结果：failure 用于展示与持久化，retriable 决定 Worker 是重试还是失败。 */
data class ClassifiedSyncFailure(
    val failure: SyncFailure,
    val retriable: Boolean,
)

/** 同步前置配置缺失/非法：消息沿用原有人话，码用于结构化输出。 */
class SyncConfigException(
    val code: SyncFailure.Code,
    message: String,
) : IllegalStateException(message)
