package com.hippo.ehviewer.ui.main

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.i18n.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 下载卡右侧主操作按状态选：已完成绝不能走开始下载。 */
class DownloadCardActionTest {

    @Test
    fun `下载中和等待中都是暂停`() {
        assertEquals(DownloadCardAction.Pause, downloadCardAction(com.ehviewer.core.database.model.DownloadInfo.STATE_DOWNLOAD))
        assertEquals(DownloadCardAction.Pause, downloadCardAction(com.ehviewer.core.database.model.DownloadInfo.STATE_WAIT))
    }

    @Test
    fun `已完成是阅读，不是重新下载`() {
        assertEquals(DownloadCardAction.Read, downloadCardAction(com.ehviewer.core.database.model.DownloadInfo.STATE_FINISH))
    }

    @Test
    fun `已暂停和失败可以继续或重试`() {
        assertEquals(DownloadCardAction.Start, downloadCardAction(com.ehviewer.core.database.model.DownloadInfo.STATE_NONE))
        assertEquals(DownloadCardAction.Start, downloadCardAction(com.ehviewer.core.database.model.DownloadInfo.STATE_FAILED))
    }

    @Test
    fun `无效状态不给操作`() {
        assertEquals(DownloadCardAction.None, downloadCardAction(com.ehviewer.core.database.model.DownloadInfo.STATE_INVALID))
    }

    @Test
    fun `失败给重试文字，暂停与未启动给继续下载文字，其余沿用图标`() {
        assertEquals(R.string.action_retry, downloadCardActionLabelRes(DownloadInfo.STATE_FAILED))
        assertEquals(R.string.nhentai_download_resume, downloadCardActionLabelRes(DownloadInfo.STATE_NONE))
        assertNull(downloadCardActionLabelRes(DownloadInfo.STATE_DOWNLOAD))
        assertNull(downloadCardActionLabelRes(DownloadInfo.STATE_WAIT))
        assertNull(downloadCardActionLabelRes(DownloadInfo.STATE_FINISH))
        assertNull(downloadCardActionLabelRes(DownloadInfo.STATE_INVALID))

        assertEquals(R.string.downloads_action_pause, downloadCardActionDescriptionRes(DownloadInfo.STATE_DOWNLOAD))
        assertEquals(R.string.downloads_action_pause, downloadCardActionDescriptionRes(DownloadInfo.STATE_WAIT))
        assertEquals(R.string.read, downloadCardActionDescriptionRes(DownloadInfo.STATE_FINISH))
        assertNull(downloadCardActionDescriptionRes(DownloadInfo.STATE_FAILED))
        assertNull(downloadCardActionDescriptionRes(DownloadInfo.STATE_NONE))
        assertNull(downloadCardActionDescriptionRes(DownloadInfo.STATE_INVALID))
    }

    @Test
    fun `每个有效下载状态都有可见文字或无障碍名称`() {
        val states = listOf(
            DownloadInfo.STATE_NONE,
            DownloadInfo.STATE_WAIT,
            DownloadInfo.STATE_DOWNLOAD,
            DownloadInfo.STATE_FINISH,
            DownloadInfo.STATE_FAILED,
        )
        states.forEach { state ->
            assertEquals(1, listOfNotNull(downloadCardActionLabelRes(state), downloadCardActionDescriptionRes(state)).size)
        }
        assertEquals(null, downloadCardActionLabelRes(DownloadInfo.STATE_INVALID) ?: downloadCardActionDescriptionRes(DownloadInfo.STATE_INVALID))
        assertTrue(downloadCardAction(DownloadInfo.STATE_FAILED) == DownloadCardAction.Start)
    }
}
