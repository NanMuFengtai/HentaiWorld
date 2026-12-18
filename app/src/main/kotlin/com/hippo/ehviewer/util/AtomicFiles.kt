package com.hippo.ehviewer.util

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/**
 * 小型 JSON/文本状态文件的原子替换写盘。
 *
 * 固定先写同目录 `<name>.tmp`，再 `Files.move(..., REPLACE_EXISTING, ATOMIC_MOVE)`；
 * 文件系统不支持原子移动时退化为 `REPLACE_EXISTING` 移动，**不会**直接往目标文件中间写。
 * 同一路径的写入用同一把锁串行，避免两个写者共用 `.tmp` 互相截断（ProgressStore 的
 * flush/drain、历史对象的并发保存都会走到这里）。
 */
object AtomicFiles {
    private val locks = ConcurrentHashMap<String, Any>()

    fun writeText(target: File, text: String): Boolean {
        val pathKey = runCatching { target.canonicalPath }.getOrDefault(target.absolutePath)
        val lock = locks.computeIfAbsent(pathKey) { Any() }
        synchronized(lock) {
            val tmp = File(target.parentFile, target.name + ".tmp")
            return try {
                target.parentFile?.mkdirs()
                tmp.writeText(text)
                try {
                    Files.move(
                        tmp.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                true
            } catch (t: Throwable) {
                runCatching { tmp.delete() }
                false
            }
        }
    }
}
