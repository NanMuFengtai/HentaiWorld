package com.hippo.ehviewer.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** BUG-314-01：同一帧内连续刷新也必须得到不同版本号。 */
class DownloadRefreshVersionTest {

    @Test
    fun `连续两次刷新得到不同版本号`() {
        val initial = 0
        val once = nextDownloadRefreshVersion(initial)
        val twice = nextDownloadRefreshVersion(once)
        assertNotEquals(initial, once)
        assertNotEquals(once, twice)
        assertEquals(2, twice)
        // 同一帧内连续刷新两次，最终值仍与初始值不同，不会相互抵消
        assertNotEquals(initial, twice)
    }
}
