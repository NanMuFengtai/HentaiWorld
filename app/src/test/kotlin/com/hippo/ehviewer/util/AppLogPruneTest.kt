package com.hippo.ehviewer.util

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppLogPruneTest {
    private lateinit var root: File
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    @Before
    fun setUp() {
        root = Files.createTempDirectory("hw-applog-prune").toFile()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun pruneRemovesExpiredLogsAndCrashFilesAndKeepsRecentOnes() {
        val logs = File(root, "logs").apply { mkdirs() }
        val crash = File(root, "crash").apply { mkdirs() }
        val oldLog = agedFile(logs, "hentaiworld-20261201.log", ageMillis = 8 * day)
        val boundaryLog = agedFile(logs, "hentaiworld-20261212.log", ageMillis = 7 * day)
        val recentLog = agedFile(logs, "hentaiworld-20261220.log", ageMillis = 6 * day)
        val todayLog = agedFile(logs, "hentaiworld-20261221.log", ageMillis = 0)
        val futureLog = agedFile(logs, "hentaiworld-20261222.log", ageMillis = -day)
        val oldCrash = agedFile(crash, "crash-20261201-000000.log", ageMillis = 8 * day)
        val recentCrash = agedFile(crash, "crash-20261220-000000.log", ageMillis = 6 * day)
        val todayCrash = agedFile(crash, "crash-20261221-000000.log", ageMillis = 0)
        val oldHprof = agedFile(crash, "hprof-20261201-000000.hprof", ageMillis = 8 * day)
        val oldNestedDir = File(crash, "old-nested-dir").apply {
            mkdirs()
            setLastModified(now - 8 * day)
        }

        val deleted = pruneOldLogs(logs, crash, nowMillis = now)

        assertEquals(3, deleted)
        assertFalse(oldLog.exists())
        assertFalse(oldCrash.exists())
        assertFalse(oldHprof.exists())
        assertTrue("刚好满 7 天的文件按 < deadline 口径保留", boundaryLog.exists())
        assertTrue(recentLog.exists())
        assertTrue(todayLog.exists())
        assertTrue("未来时间戳文件不得误删", futureLog.exists())
        assertTrue(recentCrash.exists())
        assertTrue(todayCrash.exists())
        assertTrue("只删普通文件，不应递归删除目录", oldNestedDir.isDirectory)
    }

    @Test
    fun missingDirectoriesAreNotCreated() {
        val logs = File(root, "logs")
        val crash = File(root, "crash")

        val deleted = pruneOldLogs(logs, crash, nowMillis = now)

        assertEquals(0, deleted)
        assertFalse("不得为清理创建 logs 目录", logs.exists())
        assertFalse("不得为清理创建 crash 目录", crash.exists())
    }

    @Test
    fun crashOnlyDirectoryIsPrunedWithoutCreatingLogsDirectory() {
        // log_enabled=false, save_crash_log=true：只有 files/crash 存在时也应清理过期崩溃文件
        val logs = File(root, "logs")
        val crash = File(root, "crash").apply { mkdirs() }
        val oldCrash = agedFile(crash, "crash-old.log", ageMillis = 8 * day)
        val todayCrash = agedFile(crash, "crash-today.log", ageMillis = 0)

        val deleted = pruneOldLogs(logs, crash, nowMillis = now)

        assertEquals(1, deleted)
        assertFalse(oldCrash.exists())
        assertTrue(todayCrash.exists())
        assertFalse(logs.exists())
    }

    @Test
    fun logsOnlyDirectoryIsPrunedWithoutCreatingCrashDirectory() {
        // 双关升级后旧版本留下的 files/logs 过期文件也应清理，但不因此创建 files/crash
        val logs = File(root, "logs").apply { mkdirs() }
        val crash = File(root, "crash")
        val oldLog = agedFile(logs, "hentaiworld-old.log", ageMillis = 8 * day)
        val todayLog = agedFile(logs, "hentaiworld-today.log", ageMillis = 0)

        val deleted = pruneOldLogs(logs, crash, nowMillis = now)

        assertEquals(1, deleted)
        assertFalse(oldLog.exists())
        assertTrue(todayLog.exists())
        assertFalse(crash.exists())
    }

    @Test
    fun emptyExistingDirectoriesAreLeftIntact() {
        val logs = File(root, "logs").apply { mkdirs() }
        val crash = File(root, "crash").apply { mkdirs() }

        assertEquals(0, pruneOldLogs(logs, crash, nowMillis = now))
        assertTrue(logs.isDirectory)
        assertTrue(crash.isDirectory)
    }

    private fun agedFile(dir: File, name: String, ageMillis: Long): File = File(dir, name).apply {
        writeText(name)
        val ok = setLastModified(now - ageMillis)
        assertTrue("设置 $name 的 mtime 失败", ok)
    }
}
