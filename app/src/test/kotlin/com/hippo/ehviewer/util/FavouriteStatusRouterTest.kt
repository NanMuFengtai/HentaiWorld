package com.hippo.ehviewer.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ④ 收藏显示层：同 gid 不同站点的收藏状态事件不能互相影响。 */
class FavouriteStatusRouterTest {
    @Test
    fun sameSiteAndGidMatchesOnly() {
        assertTrue(favouriteKeyMatches("eh", 100, "eh", 100))
        assertTrue(favouriteKeyMatches("hitomi", 100, "hitomi", 100))
        assertFalse("同 gid 不同站不能串", favouriteKeyMatches("eh", 100, "hitomi", 100))
        assertFalse(favouriteKeyMatches("eh", 100, "eh", 101))
        assertFalse(favouriteKeyMatches("picacg", 100, "nhentai", 100))
    }
}
