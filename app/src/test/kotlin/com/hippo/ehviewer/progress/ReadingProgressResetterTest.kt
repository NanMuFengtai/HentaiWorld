package com.hippo.ehviewer.progress

import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.picacg.PicacgId
import org.junit.Assert.assertEquals
import org.junit.Test

/** ① 重置已下载画廊进度：统一键换算（含哔咔完整 ObjectId 与 gidText 兜底）。 */
class ReadingProgressResetterTest {
    @Test
    fun numericSourcesUseGidString() {
        assertEquals(
            ReadingProgressTarget(SiteKey.EH, 123, "123"),
            readingProgressTargetOf(SiteKey.EH, 123, null),
        )
        assertEquals(
            ReadingProgressTarget(SiteKey.NHENTAI, 77, "77"),
            readingProgressTargetOf(SiteKey.NHENTAI, 77, null),
        )
        assertEquals(
            ReadingProgressTarget(SiteKey.JM, 55, "55"),
            readingProgressTargetOf(SiteKey.JM, 55, "ignored"),
        )
    }

    @Test
    fun picacgUsesFullHexIdOrPrefixFallback() {
        val id = "5f7a1b2c3d4e5f6a7b8c9d0e"
        val gid = PicacgId.toLongGid(id)
        assertEquals(
            ReadingProgressTarget(SiteKey.PICACG, gid, id),
            readingProgressTargetOf(SiteKey.PICACG, gid, id),
        )
        assertEquals(
            ReadingProgressTarget(SiteKey.PICACG, gid, PicacgId.prefixOf(gid)),
            readingProgressTargetOf(SiteKey.PICACG, gid, null),
        )
    }
}
