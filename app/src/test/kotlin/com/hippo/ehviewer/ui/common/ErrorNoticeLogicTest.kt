package com.hippo.ehviewer.ui.common

import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorNoticeLogicTest {

    @Test
    fun `动作按回调可用性过滤并保持分类顺序`() {
        val actions = listOf(ErrorAction.RETRY, ErrorAction.VIEW_DOWNLOADS, ErrorAction.BACK, ErrorAction.RETRY)
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.VIEW_DOWNLOADS),
            errorNoticeActions(actions, setOf(ErrorAction.RETRY, ErrorAction.VIEW_DOWNLOADS)),
        )
        assertEquals(emptyList<ErrorAction>(), errorNoticeActions(actions, emptySet()))
        assertEquals(
            listOf(ErrorAction.BACK),
            errorNoticeActions(actions, setOf(ErrorAction.BACK)),
        )
    }

    @Test
    fun `追加返回动作时去重并保持原顺序`() {
        val actions = listOf(ErrorAction.RETRY, ErrorAction.BACK)
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.BACK),
            errorNoticeActionsWith(actions, listOf(ErrorAction.BACK)),
        )
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.BACK),
            errorNoticeActionsWith(listOf(ErrorAction.RETRY), listOf(ErrorAction.BACK)),
        )
    }

    @Test
    fun `没有技术原文时不展示错误详情`() {
        assertFalse(shouldShowErrorDetails(null))
        assertFalse(shouldShowErrorDetails(""))
        assertFalse(shouldShowErrorDetails("   "))
        assertTrue(shouldShowErrorDetails("java.net.UnknownHostException: e-hentai.org"))
    }

    @Test
    fun `上下文选择走对应错误映射：图片页与更新 403`() {
        val image = ErrorMapper.classify(IllegalStateException("decode failed"), ErrorContext.IMAGE)
        assertEquals(listOf(ErrorAction.RETRY_CURRENT_PAGE, ErrorAction.NEXT_PAGE), image.actions)
        assertEquals(R.string.error_image_title, image.titleRes)

        val update403 = ErrorMapper.classifyHttp(403, ErrorContext.UPDATE)
        assertEquals(R.string.error_update_rate_limit_title, update403.titleRes)
        assertEquals(listOf(ErrorAction.RETRY_LATER), update403.actions)

        val general403 = ErrorMapper.classifyHttp(403, ErrorContext.GENERAL)
        assertEquals(R.string.error_forbidden_title, general403.titleRes)
        assertEquals(listOf(ErrorAction.RETRY), general403.actions)
    }

    @Test
    fun `阅读器整页错误追加返回后，有处理器的动作才显示`() {
        val classification = ErrorMapper.classify(
            java.net.UnknownHostException("e-hentai.org"),
            ErrorContext.GENERAL,
            hasOfflineDownloads = true,
        )
        val withBack = errorNoticeActionsWith(classification.actions, listOf(ErrorAction.BACK))
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.VIEW_DOWNLOADS, ErrorAction.BACK),
            withBack,
        )
        assertEquals(
            listOf(ErrorAction.VIEW_DOWNLOADS, ErrorAction.BACK),
            errorNoticeActions(withBack, setOf(ErrorAction.VIEW_DOWNLOADS, ErrorAction.BACK)),
        )
    }
}
