package com.hippo.ehviewer.ui.screen.research

import com.ehviewer.core.source.search.QueryMapping
import com.ehviewer.core.source.search.ResearchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** E-Hentai 详情标签 → 统一搜索页：精确标签查询与干净展示文字。 */
class TagSearchQueryTest {

    @Test
    fun ehTagBecomesExactSearchSyntaxWhileDisplayStaysClean() {
        assertEquals("parody:\"blue archive$\"", tagSearchQuery("parody:blue archive"))
        assertEquals("blue archive", tagDisplayText("parody:blue archive"))

        assertEquals("artist:fei$", tagSearchQuery("artist:fei"))
        assertEquals("fei", tagDisplayText("artist:fei"))

        assertEquals("female:\"big breasts$\"", tagSearchQuery("female:big breasts"))
        assertEquals("big breasts", tagDisplayText("female:big breasts"))
    }

    @Test
    fun displayTextAcceptsAlreadyWrappedTagSyntaxAndUnderscores() {
        assertEquals("blue archive", tagDisplayText("parody:\"blue archive$\""))
        assertEquals("blue archive", tagDisplayText("parody:blue_archive"))
        assertEquals("blue archive", tagDisplayText("  blue archive  "))
    }

    @Test
    fun blankTagProducesNothing() {
        assertEquals("", tagSearchQuery(""))
        assertEquals("", tagSearchQuery("   "))
        assertEquals("", tagDisplayText(""))
        assertEquals("", tagDisplayText("   "))
    }

    @Test
    fun ehMappingKeepsExactTagSyntaxForUnifiedSearch() {
        val raw = tagSearchQuery("parody:blue archive")
        val mapped = QueryMapping.map(raw, ResearchSource.EH, ResearchSource.EH)
        assertNull(mapped.unsupported)
        assertEquals("parody:\"blue archive$\"", mapped.text)
    }
}
