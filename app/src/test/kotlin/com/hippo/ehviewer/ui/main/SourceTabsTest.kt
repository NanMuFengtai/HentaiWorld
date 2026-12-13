package com.hippo.ehviewer.ui.main

import com.hippo.ehviewer.Sites
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceTabsTest {
    @Test fun allSectionsAreStableAndDistinct() {
        val expected = listOf(
            "eh-home eh-subscription eh-popular eh-toplist eh-favorites",
            "nh-home nh-popular nh-tags nh-favorites",
            "hitomi-home hitomi-popular",
            "htmanga-home",
            "picacg-home picacg-popular picacg-category picacg-favorites",
            "jm-home jm-favorites",
        )
        assertEquals(expected, SOURCE_PAGER_ORDER.map { site -> sourceTabs(site, true).joinToString(" ") { it.key } })
    }

    @Test fun guestHasNoPrivatePicacgTab() {
        assertEquals(sourceTabs(Sites.PICACG, true).dropLast(1), sourceTabs(Sites.PICACG, false))
    }
}
