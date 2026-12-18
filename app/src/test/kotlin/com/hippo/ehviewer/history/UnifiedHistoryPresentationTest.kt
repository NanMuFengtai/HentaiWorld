package com.hippo.ehviewer.history

import com.hippo.ehviewer.ui.tools.readerEntryPage
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedHistoryPresentationTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `time group boundaries use local midnight`() {
        val now = millis(2026, 12, 19, 10, 30)
        assertEquals(HistoryTimeGroup.TODAY, historyTimeGroup(millis(2026, 12, 19, 0, 0), now, zone))
        assertEquals(HistoryTimeGroup.TODAY, historyTimeGroup(now, now, zone))
        assertEquals(
            HistoryTimeGroup.YESTERDAY,
            historyTimeGroup(millis(2026, 12, 18, 23, 59), now, zone),
        )
        assertEquals(HistoryTimeGroup.YESTERDAY, historyTimeGroup(millis(2026, 12, 18, 0, 0), now, zone))
        assertEquals(
            HistoryTimeGroup.RECENT_SEVEN_DAYS,
            historyTimeGroup(millis(2026, 12, 12, 0, 0), now, zone),
        )
        assertEquals(
            HistoryTimeGroup.RECENT_SEVEN_DAYS,
            historyTimeGroup(millis(2026, 12, 16, 8, 0), now, zone),
        )
        assertEquals(
            HistoryTimeGroup.EARLIER,
            historyTimeGroup(millis(2026, 12, 11, 23, 59), now, zone),
        )
        // 昨日 00:00 前一毫秒属于最近七天；七天前 00:00 前一毫秒属于更早。
        assertEquals(
            HistoryTimeGroup.RECENT_SEVEN_DAYS,
            historyTimeGroup(millis(2026, 12, 18, 0, 0) - 1, now, zone),
        )
        assertEquals(
            HistoryTimeGroup.EARLIER,
            historyTimeGroup(millis(2026, 12, 12, 0, 0) - 1, now, zone),
        )
    }

    @Test
    fun `time text formats today yesterday same year and cross year`() {
        val now = millis(2027, 1, 2, 10, 30)
        assertEquals("10:15", historyTimeText(millis(2027, 1, 2, 10, 15), now, zone, "昨天"))
        assertEquals("昨天 23:05", historyTimeText(millis(2027, 1, 1, 23, 5), now, zone, "昨天"))
        assertEquals("2026-12-31 23:30", historyTimeText(millis(2026, 12, 31, 23, 30), now, zone, "昨天"))
        assertEquals("2026-12-20 08:00", historyTimeText(millis(2026, 12, 20, 8, 0), now, zone, "昨天"))
        assertEquals("", historyTimeText(0, now, zone, "昨天"))
        val sameYear = millis(2026, 12, 19, 10, 30)
        assertEquals("12-15 08:05", historyTimeText(millis(2026, 12, 15, 8, 5), sameYear, zone, "昨天"))
        assertEquals("12-01 08:00", historyTimeText(millis(2026, 12, 1, 8, 0), sameYear, zone, "昨天"))
        // 跨年时「更早/最近七天」都带年份，避免把去年 12-31 误读成今年。
        val newYear = millis(2026, 1, 3, 10, 0)
        assertEquals(
            "2025-12-31 23:30",
            historyTimeText(millis(2025, 12, 31, 23, 30), newYear, zone, "昨天"),
        )
    }

    @Test
    fun `groups are ordered today yesterday recent seven days earlier and sorted inside`() {
        val now = millis(2026, 12, 19, 10, 0)
        val entries = listOf(
            entry("old", millis(2026, 12, 1, 8, 0)),
            entry("today-old", millis(2026, 12, 19, 1, 0)),
            entry("recent", millis(2026, 12, 15, 8, 0)),
            entry("yesterday", millis(2026, 12, 18, 20, 0)),
            entry("today-new", millis(2026, 12, 19, 9, 0)),
        )
        val sections = groupHistoryEntries(entries, now, zone)
        assertEquals(
            listOf(
                HistoryTimeGroup.TODAY,
                HistoryTimeGroup.YESTERDAY,
                HistoryTimeGroup.RECENT_SEVEN_DAYS,
                HistoryTimeGroup.EARLIER,
            ),
            sections.map { it.group },
        )
        assertEquals(listOf("today-new", "today-old"), sections[0].entries.map { it.galleryId })
        assertEquals(listOf("yesterday"), sections[1].entries.map { it.galleryId })
        assertEquals(listOf("recent"), sections[2].entries.map { it.galleryId })
        assertEquals(listOf("old"), sections[3].entries.map { it.galleryId })
    }

    @Test
    fun `progress info only when progress exists and total is known`() {
        val base = entry("1", 0).copy(total = 52, page = 17, hasProgress = true)
        val info = historyProgressInfo(base)!!
        assertEquals(18, info.currentPage)
        assertEquals(52, info.totalPages)
        assertNull(info.chapterNumber)

        assertEquals(3, historyProgressInfo(base.copy(chapterNumber = 3))!!.chapterNumber)
        assertNull(historyProgressInfo(base.copy(hasProgress = false)))
        assertNull(historyProgressInfo(base.copy(total = 0)))
        assertEquals(52, historyProgressInfo(base.copy(page = 100))!!.currentPage)
        assertFalse(info.finished)
        assertTrue(historyProgressInfo(base.copy(page = 51))!!.finished)
    }

    @Test
    fun `finished entry is reread and starts from first page`() {
        val finished = entry("1", 0).copy(total = 52, page = 51, hasProgress = true)
        assertEquals(HistoryReadingAction.REREAD, historyReadingAction(finished))
        assertEquals(52, historyProgressInfo(finished)!!.currentPage)
        assertEquals(0, readerEntryPage(finished.page, finished.total))

        val halfway = finished.copy(page = 17)
        assertEquals(HistoryReadingAction.RESUME, historyReadingAction(halfway))
        assertEquals(17, readerEntryPage(halfway.page, halfway.total))

        val unknownTotal = finished.copy(total = 0, page = 10)
        assertEquals(HistoryReadingAction.REREAD, historyReadingAction(unknownTotal))
        assertNull(historyProgressInfo(unknownTotal))
        assertEquals(0, readerEntryPage(unknownTotal.page, unknownTotal.total))

        assertEquals(HistoryReadingAction.NONE, historyReadingAction(finished.copy(hasProgress = false)))
        assertEquals(HistoryReadingAction.NONE, historyReadingAction(finished.copy(hasProgress = false, page = 0)))
    }

    @Test
    fun `empty state prefers keyword no result then source empty then all empty`() {
        assertNull(historyEmptyState(entryCount = 3, keyword = "x", selectedSource = 1, totalCount = 10))
        assertEquals(
            HistoryEmptyState.SEARCH_EMPTY,
            historyEmptyState(entryCount = 0, keyword = "x", selectedSource = 1, totalCount = 10),
        )
        assertEquals(
            HistoryEmptyState.SOURCE_EMPTY,
            historyEmptyState(entryCount = 0, keyword = " ", selectedSource = 1, totalCount = 10),
        )
        assertEquals(
            HistoryEmptyState.ALL_EMPTY,
            historyEmptyState(entryCount = 0, keyword = "", selectedSource = 1, totalCount = 0),
        )
        assertEquals(
            HistoryEmptyState.ALL_EMPTY,
            historyEmptyState(entryCount = 0, keyword = "", selectedSource = null, totalCount = 0),
        )
    }

    @Test
    fun `clear summary distinguishes all single source and only source`() {
        val all = historyClearSummary(selectedSource = null, totalCount = 10, sourceCount = 3)
        assertFalse(all.singleSource)
        assertEquals(10, all.totalCount)
        assertEquals(10, all.sourceCount)
        assertTrue(all.canClearAll)

        val single = historyClearSummary(selectedSource = 2, totalCount = 10, sourceCount = 3)
        assertTrue(single.singleSource)
        assertEquals(3, single.sourceCount)
        assertEquals(10, single.totalCount)
        assertTrue(single.canClearAll)

        val onlySource = historyClearSummary(selectedSource = 2, totalCount = 3, sourceCount = 3)
        assertTrue(onlySource.singleSource)
        assertFalse(onlySource.canClearAll)

        val negative = historyClearSummary(selectedSource = 2, totalCount = -1, sourceCount = -2)
        assertEquals(0, negative.totalCount)
        assertEquals(0, negative.sourceCount)
        assertFalse(negative.canClearAll)

        val emptySource = historyClearSummary(selectedSource = 2, totalCount = 5, sourceCount = 0)
        assertEquals(0, emptySource.sourceCount)
        assertEquals(5, emptySource.totalCount)
        assertTrue(emptySource.canClearAll)
    }

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long = LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun entry(id: String, updatedAt: Long) = UnifiedHistoryEntry(
        source = "eh",
        siteIndex = 0,
        galleryId = id,
        gid = id.toLongOrNull() ?: 0,
        title = "t-$id",
        updatedAt = updatedAt,
    )
}
