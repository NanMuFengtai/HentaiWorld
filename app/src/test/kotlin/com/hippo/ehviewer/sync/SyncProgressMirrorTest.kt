package com.hippo.ehviewer.sync

import com.ehviewer.core.database.model.ProgressInfo
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.picacg.PicacgId
import com.hippo.ehviewer.progress.ProgressStore
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ③ WebDAV PROGRESS 与本地续读同口径的纯逻辑：
 * Room 打底 + ProgressStore 覆盖（带 total/chapter）、字符串 id ↔ gid 换算、旧 payload 兼容。
 */
class SyncProgressMirrorTest {
    private val picacgId = "5f7a1b2c3d4e5f6a7b8c9d0e"
    private val picacgGid = PicacgId.toLongGid(picacgId)

    @Test
    fun unifiedProgressOverridesRoomAndKeepsTotalAndChapter() {
        val merged = SyncProgressMirror.mergeSnapshot(
            roomRows = listOf(ProgressInfo(site = SiteKey.EH, gid = 42, page = 3)),
            unified = mapOf(
                "eh:42" to ProgressStore.Entry(page = 7, total = 20),
                "jm:10001" to ProgressStore.Entry(page = 4, total = 40, chapter = "501"),
            ),
            galleryKeys = setOf(SiteKey.EH to 42L, SiteKey.JM to 10001L),
        )
        assertEquals(SyncProgressMirror.Entry(7, 20, null), merged[SiteKey.EH to 42L])
        assertEquals(SyncProgressMirror.Entry(4, 40, "501"), merged[SiteKey.JM to 10001L])
        assertEquals(2, merged.size)
    }

    @Test
    fun picacgHexIdMapsToNumericGidAndOtherInvalidIdsAreIgnored() {
        val merged = SyncProgressMirror.mergeSnapshot(
            roomRows = emptyList(),
            unified = mapOf(
                "picacg:$picacgId" to ProgressStore.Entry(page = 5, total = 18, chapter = "ch-2"),
                "hitomi:abc" to ProgressStore.Entry(page = 1),
                "unknown:1" to ProgressStore.Entry(page = 1),
                "nhentai:-3" to ProgressStore.Entry(page = 1),
            ),
            galleryKeys = setOf(SiteKey.PICACG to picacgGid),
        )
        assertEquals(SyncProgressMirror.Entry(5, 18, "ch-2"), merged[SiteKey.PICACG to picacgGid])
        assertEquals(1, merged.size)
        assertEquals(picacgGid, SyncProgressMirror.gidOf(SiteKey.PICACG, picacgId))
        assertNull(SyncProgressMirror.gidOf(SiteKey.PICACG, "not-hex"))
        assertNull(SyncProgressMirror.gidOf(SiteKey.EH, "12x"))
    }

    @Test
    fun progressWithoutGalleryRowIsNotSyncedBecauseApplyWouldSkipIt() {
        val merged = SyncProgressMirror.mergeSnapshot(
            roomRows = listOf(ProgressInfo(site = SiteKey.EH, gid = 1, page = 2)),
            unified = mapOf("hitomi:777" to ProgressStore.Entry(page = 9, total = 10)),
            galleryKeys = setOf(SiteKey.EH to 1L),
        )
        assertEquals(setOf(SiteKey.EH to 1L), merged.keys)
    }

    @Test
    fun oldRemotePayloadWithOnlyPageIsStillReadableAndNewPayloadCarriesOptionalFields() {
        val old = SyncProgressMirror.parsePayload(buildJsonObject { put("page", 6) })
        assertEquals(SyncProgressMirror.Entry(6, 0, null), old)
        assertEquals(mapOf("page" to 6), old.payload())

        val full = SyncProgressMirror.Entry(8, 30, "501")
        assertEquals(mapOf("page" to 8, "total" to 30, "chapter" to "501"), full.payload())
        val decoded = SyncProgressMirror.parsePayload(
            buildJsonObject {
                put("page", 8)
                put("total", 30)
                put("chapter", "501")
            },
        )
        assertEquals(full, decoded)
    }

    @Test
    fun negativePageIsClampedAndBlankChapterDropped() {
        val entry = SyncProgressMirror.parsePayload(
            buildJsonObject {
                put("page", -4)
                put("chapter", "  ")
            },
        )
        assertEquals(0, entry.page)
        assertNull(entry.chapter)
        assertTrue("page" in entry.payload())
    }

    @Test
    fun picacgMissingGidTextFindsExistingFullIdByPrefix() {
        assertEquals(
            picacgId,
            SyncProgressMirror.resolvePicacgId(picacgGid, null, listOf(picacgId)),
        )
        assertEquals(
            picacgId,
            SyncProgressMirror.resolvePicacgId(picacgGid, picacgId, emptyList()),
        )
        assertNull(SyncProgressMirror.resolvePicacgId(picacgGid, null, emptyList()))
        // 15 位前缀本身不算完整 id，别的本子也不匹配
        assertNull(
            SyncProgressMirror.resolvePicacgId(
                picacgGid,
                null,
                listOf(PicacgId.prefixOf(picacgGid), "aaaaaaaaaaaaaaaaaaaaaaaa"),
            ),
        )
    }
}
