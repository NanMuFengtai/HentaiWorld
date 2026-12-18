package com.hippo.ehviewer.ui.main

import org.junit.Assert.assertEquals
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
}
