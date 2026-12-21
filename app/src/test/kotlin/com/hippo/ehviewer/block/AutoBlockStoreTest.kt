package com.hippo.ehviewer.block

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBlockStoreTest {

    @Test
    fun normalizeTrimsDropsInvalidDedupesAndOrsFlagsInFirstSeenOrder() {
        val input = listOf(
            AutoBlockRule("  abc ", matchTitle = true, matchTag = false),
            AutoBlockRule("", matchTitle = true, matchTag = true),
            AutoBlockRule("   ", matchTitle = true, matchTag = true),
            AutoBlockRule("off", matchTitle = false, matchTag = false),
            AutoBlockRule("abc", matchTitle = false, matchTag = true),
            AutoBlockRule("ABC", matchTitle = false, matchTag = true),
            AutoBlockRule(" tag:ai ", matchTitle = false, matchTag = true),
            AutoBlockRule("tag:ai", matchTitle = true, matchTag = false),
        )
        assertEquals(
            listOf(
                AutoBlockRule("abc", matchTitle = true, matchTag = true),
                AutoBlockRule("ABC", matchTitle = false, matchTag = true),
                AutoBlockRule("tag:ai", matchTitle = true, matchTag = true),
            ),
            normalizeAutoBlockRules(input),
        )
    }

    @Test
    fun invalidRuleIsDroppedBeforeDedupe() {
        val input = listOf(
            AutoBlockRule("x", matchTitle = false, matchTag = false),
            AutoBlockRule(" x ", matchTitle = true, matchTag = false),
        )
        assertEquals(listOf(AutoBlockRule("x", true, false)), normalizeAutoBlockRules(input))
        assertTrue(normalizeAutoBlockRules(emptyList()).isEmpty())
    }

    @Test
    fun jsonRoundTripIsNormalizedAndUnknownFieldsIgnored() {
        val normalized = listOf(
            AutoBlockRule("abc", true, true),
            AutoBlockRule("中文 关键字", false, true),
        )
        val encoded = encodeAutoBlockRules(
            listOf(
                AutoBlockRule(" abc ", true, false),
                AutoBlockRule("abc", false, true),
                AutoBlockRule("中文 关键字", false, true),
            ),
        )
        assertEquals(normalized, decodeAutoBlockRules(encoded))

        val withUnknown = """[{"keyword":"abc","matchTitle":true,"matchTag":false,"future":1}]"""
        assertEquals(listOf(AutoBlockRule("abc", true, false)), decodeAutoBlockRules(withUnknown))
        assertEquals(emptyList<AutoBlockRule>(), decodeAutoBlockRules("[]"))
        assertEquals(emptyList<AutoBlockRule>(), decodeAutoBlockRules(null))
        assertEquals(emptyList<AutoBlockRule>(), decodeAutoBlockRules("  "))
    }

    @Test
    fun malformedJsonReturnsNullForSafeEmptyFallback() {
        listOf(
            "not json",
            "[{",
            "{}",
            """[{"keyword":"abc","matchTitle":true}]""",
            """[{"keyword":1,"matchTitle":true,"matchTag":false}]""",
        ).forEach { raw ->
            assertNull("应当识别为损坏内容：$raw", decodeAutoBlockRules(raw))
        }
    }
}
