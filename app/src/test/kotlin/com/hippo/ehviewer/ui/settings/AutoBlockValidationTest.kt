package com.hippo.ehviewer.ui.settings

import com.hippo.ehviewer.block.AutoBlockRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoBlockValidationTest {

    @Test
    fun `空白关键字优先报空白，条件未勾报至少一项`() {
        val existing = emptyList<AutoBlockRule>()
        assertEquals(
            AutoBlockDraftError.Blank,
            validateAutoBlockDraft("   ", matchTitle = false, matchTag = false, existingRules = existing),
        )
        assertEquals(
            AutoBlockDraftError.NoCondition,
            validateAutoBlockDraft("AI", matchTitle = false, matchTag = false, existingRules = existing),
        )
        assertNull(validateAutoBlockDraft("AI", matchTitle = true, matchTag = false, existingRules = existing))
        assertNull(validateAutoBlockDraft("AI", matchTitle = false, matchTag = true, existingRules = existing))
    }

    @Test
    fun `长度上限按trim后字符数判断`() {
        val existing = emptyList<AutoBlockRule>()
        val max = "a".repeat(AUTO_BLOCK_KEYWORD_MAX_LENGTH)
        val tooLong = "a".repeat(AUTO_BLOCK_KEYWORD_MAX_LENGTH + 1)

        assertNull(validateAutoBlockDraft("  $max  ", matchTitle = true, matchTag = false, existingRules = existing))
        assertEquals(
            AutoBlockDraftError.TooLong,
            validateAutoBlockDraft(tooLong, matchTitle = true, matchTag = false, existingRules = existing),
        )
        assertEquals(
            AutoBlockDraftError.TooLong,
            validateAutoBlockDraft(" $tooLong ", matchTitle = false, matchTag = true, existingRules = existing),
        )
        assertEquals(
            AutoBlockDraftError.NoCondition,
            validateAutoBlockDraft(tooLong, matchTitle = false, matchTag = false, existingRules = existing),
        )
    }

    @Test
    fun `重复关键字按trim后完全相同且区分大小写，编辑排除自身`() {
        val existing = listOf(
            AutoBlockRule("AI", matchTitle = true, matchTag = false),
            AutoBlockRule("防屏蔽", matchTitle = false, matchTag = true),
        )
        assertEquals(
            AutoBlockDraftError.Duplicate,
            validateAutoBlockDraft(" AI ", matchTitle = true, matchTag = false, existingRules = existing),
        )
        assertNull(
            validateAutoBlockDraft("ai", matchTitle = true, matchTag = false, existingRules = existing),
        )
        assertNull(
            validateAutoBlockDraft("AI", matchTitle = true, matchTag = false, existingRules = existing, editingIndex = 0),
        )
        assertEquals(
            AutoBlockDraftError.Duplicate,
            validateAutoBlockDraft("防屏蔽", matchTitle = true, matchTag = false, existingRules = existing, editingIndex = 0),
        )
    }

    @Test
    fun `新规则追加末尾，编辑原位替换，只trim首尾并保留内部空格`() {
        val existing = listOf(
            AutoBlockRule("first", matchTitle = true, matchTag = false),
            AutoBlockRule("second", matchTitle = false, matchTag = true),
        )

        val appended = buildAutoBlockRules(
            existingRules = existing,
            keyword = "  female:big  breasts  ",
            matchTitle = false,
            matchTag = true,
            editingIndex = null,
        )
        assertEquals(
            listOf(
                existing[0],
                existing[1],
                AutoBlockRule("female:big  breasts", matchTitle = false, matchTag = true),
            ),
            appended,
        )

        val edited = buildAutoBlockRules(
            existingRules = existing,
            keyword = "  new title  ",
            matchTitle = true,
            matchTag = true,
            editingIndex = 1,
        )
        assertEquals(
            listOf(
                existing[0],
                AutoBlockRule("new title", matchTitle = true, matchTag = true),
            ),
            edited,
        )
    }
}
