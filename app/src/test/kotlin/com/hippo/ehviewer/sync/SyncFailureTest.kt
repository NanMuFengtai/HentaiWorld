package com.hippo.ehviewer.sync

import androidx.work.Data
import com.ehviewer.core.sync.DavException
import java.io.IOException
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncFailureTest {

    @Test
    fun davStatusKindsMapToStableCodesAndRetryPolicy() {
        val cases = listOf(
            Triple(DavException.Kind.UNAUTHORIZED, 401, SyncFailure.Code.AUTH_FAILED),
            Triple(DavException.Kind.UNAUTHORIZED, 403, SyncFailure.Code.AUTH_FAILED),
            Triple(DavException.Kind.NOT_FOUND, 404, SyncFailure.Code.NOT_FOUND),
            Triple(DavException.Kind.CONFLICT, 409, SyncFailure.Code.CONFLICT),
            Triple(DavException.Kind.METHOD_NOT_ALLOWED, 405, SyncFailure.Code.METHOD_NOT_ALLOWED),
            Triple(DavException.Kind.LOCKED, 423, SyncFailure.Code.LOCKED),
            Triple(DavException.Kind.INSUFFICIENT_STORAGE, 507, SyncFailure.Code.INSUFFICIENT_STORAGE),
            Triple(DavException.Kind.RATE_LIMITED, 429, SyncFailure.Code.RATE_LIMITED),
            Triple(DavException.Kind.SERVER, 503, SyncFailure.Code.SERVER_ERROR),
        )
        cases.forEach { (kind, status, code) ->
            val classified = SyncFailure.classify(DavException(kind, status, "敏感原文不能外泄"))
            assertEquals(code, classified.failure.code)
            assertEquals(status, classified.failure.httpStatus)
            assertEquals(
                "只有网络/5xx/限流可重试",
                kind == DavException.Kind.SERVER || kind == DavException.Kind.NETWORK || kind == DavException.Kind.RATE_LIMITED,
                classified.retriable,
            )
        }
        val network = SyncFailure.classify(DavException(DavException.Kind.NETWORK, null, "x"))
        assertEquals(SyncFailure.Code.NETWORK_ERROR, network.failure.code)
        assertNull(network.failure.httpStatus)
        assertTrue(network.retriable)
    }

    @Test
    fun protocolDetailsMapToSpecificCodes() {
        val expected = mapOf(
            DavException.Detail.REMOTE_LOG_SIZE_MISMATCH to SyncFailure.Code.REMOTE_LOG_SIZE_MISMATCH,
            DavException.Detail.REMOTE_LOG_CORRUPT to SyncFailure.Code.REMOTE_LOG_CORRUPT,
            DavException.Detail.UPLOAD_VERIFY_MISMATCH to SyncFailure.Code.UPLOAD_VERIFY_FAILED,
            DavException.Detail.PROPFIND_UNPARSEABLE to SyncFailure.Code.PROTOCOL_ERROR,
            DavException.Detail.PROPFIND_TARGET_MISSING to SyncFailure.Code.PROTOCOL_ERROR,
            DavException.Detail.TOO_MANY_REDIRECTS to SyncFailure.Code.PROTOCOL_ERROR,
            null to SyncFailure.Code.PROTOCOL_ERROR,
        )
        expected.forEach { (detail, code) ->
            val classified = SyncFailure.classify(
                DavException(DavException.Kind.PROTOCOL, null, "raw", null, detail),
            )
            assertEquals(code, classified.failure.code)
            assertFalse("协议错误不应自动重试", classified.retriable)
        }
    }

    @Test
    fun configLocalAndUnknownFailuresStayNonRetriableExceptLegacyUnknown() {
        val config = SyncFailure.classify(
            SyncConfigException(SyncFailure.Code.CONFIG_EMPTY_URL, "请先填写 WebDAV 服务器地址"),
        )
        assertEquals(SyncFailure.Code.CONFIG_EMPTY_URL, config.failure.code)
        assertFalse(config.retriable)

        val localParse = SyncFailure.classify(SerializationException("bad local json"))
        assertEquals(SyncFailure.Code.LOCAL_PARSE, localParse.failure.code)
        assertFalse(localParse.retriable)

        val localIo = SyncFailure.classify(IOException("disk"))
        assertEquals(SyncFailure.Code.LOCAL_IO, localIo.failure.code)
        assertFalse(localIo.retriable)

        // 旧 Worker 对 IllegalArgument/IllegalState 直接失败；保留该策略，其它未知异常保留重试。
        assertFalse(SyncFailure.classify(IllegalArgumentException("x")).retriable)
        assertFalse(SyncFailure.classify(IllegalStateException("x")).retriable)
        val unknown = SyncFailure.classify(RuntimeException("x"))
        assertEquals(SyncFailure.Code.UNKNOWN, unknown.failure.code)
        assertTrue(unknown.retriable)
    }

    @Test
    fun encodeParseRoundTripAndRejectMalformed() {
        val withStatus = SyncFailure(SyncFailure.Code.NOT_FOUND, 404)
        assertEquals("NOT_FOUND|404", withStatus.encode())
        assertEquals(withStatus, SyncFailure.parse(withStatus.encode()))

        val noStatus = SyncFailure(SyncFailure.Code.REMOTE_LOG_CORRUPT)
        assertEquals("REMOTE_LOG_CORRUPT", noStatus.encode())
        assertEquals(noStatus, SyncFailure.parse(noStatus.encode()))

        assertNull(SyncFailure.parse(null))
        assertNull(SyncFailure.parse(""))
        assertNull(SyncFailure.parse("NOT_A_CODE|401"))
        assertNull(SyncFailure.parse("AUTH_FAILED|401|extra"))
        assertNull(SyncFailure.parse("auth_failed|401"))
        assertEquals(SyncFailure(SyncFailure.Code.AUTH_FAILED), SyncFailure.parse("AUTH_FAILED|999"))
    }

    @Test
    fun outputDataContainsOnlyStableCodeAndHttpStatus() {
        val failure = SyncFailure(SyncFailure.Code.AUTH_FAILED, 403)
        val data = failure.toData()
        assertEquals(setOf(SyncFailure.KEY_CODE, SyncFailure.KEY_HTTP_STATUS), data.keyValueMap.keys)
        assertEquals("AUTH_FAILED", data.getString(SyncFailure.KEY_CODE))
        assertEquals(403, data.getInt(SyncFailure.KEY_HTTP_STATUS, 0))
        assertEquals(failure, SyncFailure.fromData(data))

        val noStatus = SyncFailure(SyncFailure.Code.NETWORK_ERROR)
        val noStatusData = noStatus.toData()
        assertEquals(setOf(SyncFailure.KEY_CODE), noStatusData.keyValueMap.keys)
        assertEquals(noStatus, SyncFailure.fromData(noStatusData))

        assertNull(SyncFailure.fromData(null))
        assertNull(SyncFailure.fromData(Data.Builder().putString(SyncFailure.KEY_CODE, "NOPE").build()))
        assertEquals(
            SyncFailure(SyncFailure.Code.NOT_FOUND),
            SyncFailure.fromData(Data.Builder().putString(SyncFailure.KEY_CODE, "NOT_FOUND").putInt(SyncFailure.KEY_HTTP_STATUS, 42).build()),
        )
    }

    @Test
    fun resolvePrefersOutputDataThenPersistedFailure() {
        val output = SyncFailure(SyncFailure.Code.AUTH_FAILED, 401).toData()
        assertEquals(
            SyncFailure(SyncFailure.Code.AUTH_FAILED, 401),
            SyncFailure.resolve(output, "NOT_FOUND|404"),
        )
        assertEquals(
            SyncFailure(SyncFailure.Code.NOT_FOUND, 404),
            SyncFailure.resolve(null, "NOT_FOUND|404"),
        )
        assertEquals(
            SyncFailure(SyncFailure.Code.NOT_FOUND, 404),
            SyncFailure.resolve(Data.Builder().build(), "NOT_FOUND|404"),
        )
        assertNull(SyncFailure.resolve(null, "garbage"))
    }

    @Test
    fun everyCodeHasDistinctHumanTextAndStatusIsIncluded() {
        val texts = SyncFailure.Code.entries.map { SyncFailure(it).describe() }
        assertTrue(texts.all { it.isNotBlank() })
        assertEquals("每个错误码应有独立人话文案", SyncFailure.Code.entries.size, texts.toSet().size)
        val auth = SyncFailure(SyncFailure.Code.AUTH_FAILED, 401).describe()
        assertTrue(auth, auth.contains("认证失败") && auth.contains("HTTP 401"))
        val network = SyncFailure(SyncFailure.Code.NETWORK_ERROR).describe()
        assertTrue(network, network.contains("网络"))
        assertFalse(network, network.contains("HTTP"))
    }

    @Test
    fun autoSyncNotificationUsesSharedReasonWithGenericFallback() {
        assertEquals(
            "检查服务器地址与网络；点开可手动同步一次看具体原因",
            AutoSyncNotifier.repeatedFailureText(null),
        )
        assertEquals(
            "检查服务器地址与网络；点开可手动同步一次看具体原因",
            AutoSyncNotifier.repeatedFailureText("garbage"),
        )
        assertEquals(
            SyncFailure(SyncFailure.Code.REMOTE_LOG_CORRUPT).describe(),
            AutoSyncNotifier.repeatedFailureText("REMOTE_LOG_CORRUPT"),
        )
    }
}
