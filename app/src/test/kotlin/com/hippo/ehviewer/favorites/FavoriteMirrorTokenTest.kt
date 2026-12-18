package com.hippo.ehviewer.favorites

import com.hippo.ehviewer.mirroredFavoriteToken
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 收藏本地镜像的 token 合并规则：新拿到的非空 token 优先；旧调用没传或传空时保留
 * 已有 token（旧行 token 为空则重新同步补上），避免同步把 token 洗成空串。
 */
class FavoriteMirrorTokenTest {

    @Test
    fun `providedTokenWinsOrKeepsExisting`() {
        assertEquals("new-token", mirroredFavoriteToken("new-token", "old-token"))
        assertEquals("new-token", mirroredFavoriteToken("new-token", null))
        assertEquals("new-token", mirroredFavoriteToken("new-token", ""))
        assertEquals("old-token", mirroredFavoriteToken(null, "old-token"))
        assertEquals("old-token", mirroredFavoriteToken("", "old-token"))
        assertEquals("old-token", mirroredFavoriteToken("   ", "old-token"))
        assertEquals("", mirroredFavoriteToken(null, null))
        assertEquals("", mirroredFavoriteToken(" ", ""))
    }
}
