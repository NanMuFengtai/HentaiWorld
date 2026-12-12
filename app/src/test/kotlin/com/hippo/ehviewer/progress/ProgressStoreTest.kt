package com.hippo.ehviewer.progress

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * 统一阅读进度表：砖家 12-13 点的硬指标「异常退出重新打开，阅读进度不丢失」。
 *
 * 这里钉的是行为不是实现：写入后能读到、重新 bind（≈进程重启）还读得到、
 * 同一本往回翻覆盖成新位置、不同源同 id 不串味、文件坏了不崩。
 */
class ProgressStoreTest {

    private val file: File = File(System.getProperty("java.io.tmpdir"), "hw-progress-test-${System.nanoTime()}.json")

    @Before
    fun setup() {
        ProgressStore.bind(file)
        ProgressStore.resetForTest()
        ProgressStore.bind(file)
    }

    /** 写了就能读到，总页数也一起存。 */
    @Test
    fun writesAndReadsBack() {
        ProgressStore.set("hitomi", 1234L, 7, 20)
        ProgressStore.flush()
        assertEquals(7, ProgressStore.pageOf("hitomi", 1234L))
        assertEquals(20, ProgressStore.entryOf("hitomi", 1234L)?.total)
    }

    /** 重新 bind 等于杀进程重启，进度还在。 */
    @Test
    fun survivesRebind() {
        ProgressStore.set("htmanga", 999L, 3, 12)
        ProgressStore.flush()
        ProgressStore.bind(file)
        assertEquals(3, ProgressStore.pageOf("htmanga", 999L))
    }

    /** 同一本往回翻，存的是最后停留的位置而不是最远的。 */
    @Test
    fun backwardTurnOverwrites() {
        ProgressStore.set("eh", 42L, 30, 50)
        ProgressStore.flush()
        ProgressStore.set("eh", 42L, 5, 50)
        ProgressStore.flush()
        assertEquals(5, ProgressStore.pageOf("eh", 42L))
    }

    /** 不同源的同 id 不串味。 */
    @Test
    fun sourcesDoNotLeak() {
        ProgressStore.set("eh", 100L, 1, 10)
        ProgressStore.set("nhentai", 100L, 9, 10)
        ProgressStore.flush()
        assertEquals(1, ProgressStore.pageOf("eh", 100L))
        assertEquals(9, ProgressStore.pageOf("nhentai", 100L))
    }

    /** 没记录返回 null，非法 id 不写。 */
    @Test
    fun missingIsNullAndInvalidIdIgnored() {
        assertNull(ProgressStore.pageOf("hitomi", 555L))
        ProgressStore.set("hitomi", 0L, 3)
        ProgressStore.flush()
        assertNull(ProgressStore.pageOf("hitomi", 0L))
    }

    /** 文件坏了当空表，不崩，之后照常写。 */
    @Test
    fun corruptFileStartsEmpty() {
        file.writeText("{ not json")
        ProgressStore.bind(file)
        assertNull(ProgressStore.pageOf("eh", 1L))
        ProgressStore.set("eh", 1L, 2, 5)
        ProgressStore.flush()
        assertEquals(2, ProgressStore.pageOf("eh", 1L))
    }
}
