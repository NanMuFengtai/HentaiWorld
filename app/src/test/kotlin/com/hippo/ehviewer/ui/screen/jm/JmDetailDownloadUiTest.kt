package com.hippo.ehviewer.ui.screen.jm

import com.ehviewer.core.i18n.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 禁漫详情页会话内下载状态：下载中 / 已下完 / 其余可下载。 */
class JmDetailDownloadUiTest {

    @Test
    fun downloadingShowsSpinnerAndDisables() {
        val ui = jmDetailDownloadUi(downloading = true, downloadDone = 3, downloadTotal = 20)
        assertEquals(R.string.download_state_downloading, ui.labelRes)
        assertFalse(ui.enabled)
        assertTrue(ui.loading)
    }

    @Test
    fun finishedDisablesDownload() {
        val ui = jmDetailDownloadUi(downloading = false, downloadDone = 20, downloadTotal = 20)
        assertEquals(R.string.download_state_downloaded, ui.labelRes)
        assertFalse(ui.enabled)
        assertFalse(ui.loading)
    }

    @Test
    fun idleOrPartialStaysDownloadable() {
        val idle = jmDetailDownloadUi(downloading = false, downloadDone = 0, downloadTotal = 0)
        assertEquals(R.string.download, idle.labelRes)
        assertTrue(idle.enabled)

        val partial = jmDetailDownloadUi(downloading = false, downloadDone = 5, downloadTotal = 20)
        assertEquals(R.string.download, partial.labelRes)
        assertTrue(partial.enabled)
        assertFalse(partial.loading)
    }
}
