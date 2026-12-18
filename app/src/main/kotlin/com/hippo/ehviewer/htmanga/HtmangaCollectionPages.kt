package com.hippo.ehviewer.htmanga

import com.ehviewer.core.source.SourceGallery
import com.hippo.ehviewer.ui.common.pagesMetaText
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** 合集补页缓存命中结果：已拿到页数 / 刚失败在冷却 / 没缓存。 */
internal sealed interface CollectionPagesLookup {
    data class Hit(val pages: Int) : CollectionPagesLookup
    data object CoolingDown : CollectionPagesLookup
    data object Missing : CollectionPagesLookup
}

/**
 * 合集本总页数缓存：内存 + `cacheDir/htmanga/collection-pages.tsv`。
 *
 * 成功缓存 7 天；失败只在内存冷却 5 分钟（不落盘，避免一次断网带到下次启动）。
 * 缓存条目带话数：列表上的「N 話」变了（合集新增章节）就视为过期，重新取。
 */
internal class HtmangaCollectionPageStore(
    private val file: File? = null,
    private val now: () -> Long = System::currentTimeMillis,
    private val successTtlMs: Long = 7L * 24 * 60 * 60 * 1000,
    private val failureTtlMs: Long = 5L * 60 * 1000,
) {
    private data class Entry(val chapterCount: Int, val pages: Int?, val expiresAtMs: Long)

    private val lock = Any()
    private val entries = HashMap<String, Entry>()

    init {
        load()
    }

    fun lookup(id: String, chapterCount: Int): CollectionPagesLookup = synchronized(lock) {
        val entry = entries[id]
        if (entry == null || entry.chapterCount != chapterCount || entry.expiresAtMs <= now()) {
            if (entry != null && entry.expiresAtMs <= now()) entries.remove(id)
            CollectionPagesLookup.Missing
        } else if (entry.pages == null) {
            CollectionPagesLookup.CoolingDown
        } else {
            CollectionPagesLookup.Hit(entry.pages)
        }
    }

    fun putSuccess(id: String, chapterCount: Int, pages: Int) {
        synchronized(lock) {
            entries[id] = Entry(chapterCount, pages, now() + successTtlMs)
            saveLocked()
        }
    }

    fun putFailure(id: String, chapterCount: Int) {
        synchronized(lock) {
            entries[id] = Entry(chapterCount, null, now() + failureTtlMs)
        }
    }

    private fun load() {
        val target = file ?: return
        if (!target.isFile) return
        val parsed = runCatching {
            target.readLines().mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size != 4) return@mapNotNull null
                val id = parts[0].takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val chapterCount = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                val pages = parts[2].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                val expiresAt = parts[3].toLongOrNull() ?: return@mapNotNull null
                id to Entry(chapterCount, pages, expiresAt)
            }
        }.getOrDefault(emptyList())
        synchronized(lock) {
            val current = now()
            for ((id, entry) in parsed) {
                if (entry.expiresAtMs > current) entries[id] = entry
            }
        }
    }

    private fun saveLocked() {
        val target = file ?: return
        runCatching {
            target.parentFile?.mkdirs()
            val current = now()
            val text = entries.entries
                .filter { it.value.pages != null && it.value.expiresAtMs > current }
                .joinToString("\n") { (id, entry) -> "$id\t${entry.chapterCount}\t${entry.pages}\t${entry.expiresAtMs}" }
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(text)
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

/**
 * 给列表/搜索里的合集本补真实总页数。
 *
 * 每个合集只请求一次详情页（章节标题里已带各话页数，不逐话请求）；并发上限 2，
 * 全页等待预算到了就返回已有结果，没拿到的任务继续在后台跑完并写缓存，下次刷新直接用。
 * 同一 id 的并发请求合并成一个；失败冷却 5 分钟，不刷重试。
 */
internal class HtmangaCollectionEnricher(
    private val store: HtmangaCollectionPageStore,
    private val scope: CoroutineScope,
    private val fetch: suspend (String) -> Int?,
    private val maxConcurrent: Int = 2,
) {
    private val semaphore = Semaphore(maxConcurrent)
    private val lock = Any()
    private val inFlight = HashMap<String, Deferred<Int?>>()

    suspend fun enrich(galleries: List<SourceGallery>, budgetMs: Long = 1_500L): List<SourceGallery> {
        val targets = galleries.filter { it.pageCount <= 0 && (it.chapterCount ?: 0) > 0 }
        if (targets.isEmpty()) return galleries

        val resolved = HashMap<String, Int>()
        val waitFor = LinkedHashMap<String, Deferred<Int?>>()
        for (gallery in targets) {
            if (gallery.id in waitFor) continue
            val chapterCount = gallery.chapterCount ?: continue
            when (val lookup = store.lookup(gallery.id, chapterCount)) {
                is CollectionPagesLookup.Hit -> resolved[gallery.id] = lookup.pages
                CollectionPagesLookup.CoolingDown -> Unit
                CollectionPagesLookup.Missing -> waitFor[gallery.id] = start(gallery.id, chapterCount)
            }
        }

        if (waitFor.isNotEmpty()) {
            withTimeoutOrNull(budgetMs) {
                for ((id, deferred) in waitFor) {
                    val pages = deferred.await()
                    if (pages != null) resolved[id] = pages
                }
            }
            // 预算到期后，已经完成但还没轮到 await 的结果也收下，别白等。
            for ((id, deferred) in waitFor) {
                if (id in resolved || !deferred.isCompleted) continue
                val pages = runCatching { deferred.await() }.getOrNull()
                if (pages != null) resolved[id] = pages
            }
        }

        if (resolved.isEmpty()) return galleries
        return galleries.map { gallery ->
            val pages = resolved[gallery.id]
            if (pages != null && gallery.pageCount <= 0 && (gallery.chapterCount ?: 0) > 0) {
                gallery.copy(pageCount = pages)
            } else {
                gallery
            }
        }
    }

    private fun start(id: String, chapterCount: Int): Deferred<Int?> = synchronized(lock) {
        val running = inFlight[id]
        if (running != null && running.isActive) return running
        val deferred = scope.async {
            semaphore.withPermit {
                val pages = try {
                    fetch(id)?.takeIf { it > 0 }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                if (pages != null) {
                    store.putSuccess(id, chapterCount, pages)
                } else {
                    store.putFailure(id, chapterCount)
                }
                pages
            }
        }
        inFlight[id] = deferred
        deferred.invokeOnCompletion {
            synchronized(lock) {
                if (inFlight[id] === deferred) inFlight.remove(id)
            }
        }
        deferred
    }
}

/** 把后台补到的总页数按 id 合并回当前列表（当前已有页数的不覆盖，别的条目原样保留）。 */
internal fun mergeCollectionPages(
    current: List<SourceGallery>,
    enriched: List<SourceGallery>,
): List<SourceGallery> {
    if (enriched.isEmpty()) return current
    val byId = enriched.associateBy { it.id }
    return current.map { item ->
        val patch = byId[item.id] ?: return@map item
        if (item.pageCount <= 0 && patch.pageCount > 0 && patch.chapterCount == item.chapterCount) {
            item.copy(pageCount = patch.pageCount)
        } else {
            item
        }
    }
}

/**
 * 绅士漫画卡片第二行文案（列表/搜索共用）：
 * 合集已补到总页数 →「N 话 · X 页」；只知话数 →「N 话」；普通本 →「X 页」；全未知 → null（不显示 0P）。
 * 单位由调用方传入本地化后的文案（中文 页/话，英文 p/ch），见 [pagesMetaText]。
 */
internal fun htmangaCardMeta(
    pageCount: Int,
    chapterCount: Int?,
    pagesUnit: String = "页",
    chaptersUnit: String = "话",
): String? = pagesMetaText(pageCount, chapterCount, pagesUnit, chaptersUnit)
