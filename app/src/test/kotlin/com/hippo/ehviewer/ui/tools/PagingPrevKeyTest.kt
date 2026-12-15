package com.hippo.ehviewer.ui.tools

import androidx.paging.PagingSource.LoadParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 12-16 OOM 回归：E-Hentai 随机/末页/跳页刷新后，列表停在顶部会不断自动 Prepend，
 * 几十页后把 192MB 堆撑爆。刷新结果不能再暴露 prev。
 */
class PagingPrevKeyTest {

    @Test
    fun refreshDropsPrevKeySoListDoesNotPrependForever() {
        assertNull(prevKeyAfterLoad(LoadParams.Refresh(key = "1", loadSize = 25, placeholdersEnabled = false), "801"))
        assertNull(prevKeyAfterLoad(LoadParams.Refresh(key = null, loadSize = 25, placeholdersEnabled = false), "801"))
    }

    @Test
    fun appendDropsPrevKeyButKeepsExistingNextChain() {
        assertNull(prevKeyAfterLoad(LoadParams.Append(key = "801", loadSize = 25, placeholdersEnabled = false), "3324"))
    }

    @Test
    fun realPrependStillCarriesPrevChain() {
        assertEquals(
            "3324",
            prevKeyAfterLoad(LoadParams.Prepend(key = "801", loadSize = 25, placeholdersEnabled = false), "3324"),
        )
    }
}
