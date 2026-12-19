package com.hippo.ehviewer.ui.screen.nhentai

import com.ehviewer.core.i18n.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** nhentai 详情页下载按钮的三态映射（完成 / 下载中 / 有未完成记录 / 无记录）。 */
class NhentaiDetailDownloadUiTest {

    @Test
    fun completedWinsAndDisablesDownload() {
        val ui = nhentaiDetailDownloadUi(completed = true, downloading = true, hasRecord = true)
        assertEquals(R.string.download_state_downloaded, ui.labelRes)
        assertFalse(ui.enabled)
        assertFalse(ui.loading)
    }

    @Test
    fun downloadingShowsSpinnerAndDisables() {
        val ui = nhentaiDetailDownloadUi(completed = false, downloading = true, hasRecord = true)
        assertEquals(R.string.download_state_downloading, ui.labelRes)
        assertFalse(ui.enabled)
        assertTrue(ui.loading)
    }

    @Test
    fun unfinishedRecordOffersRetry() {
        val ui = nhentaiDetailDownloadUi(completed = false, downloading = false, hasRecord = true)
        assertEquals(R.string.action_retry, ui.labelRes)
        assertTrue(ui.enabled)
        assertFalse(ui.loading)
    }

    @Test
    fun noRecordOffersDownload() {
        val ui = nhentaiDetailDownloadUi(completed = false, downloading = false, hasRecord = false)
        assertEquals(R.string.download, ui.labelRes)
        assertTrue(ui.enabled)
        assertFalse(ui.loading)
    }
}
