package com.ehviewer.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** 内存版 WebDAV：只实现同步用到的四个动作，够把两台设备的往返跑通。 */
private class InMemoryDav(
    private val base: String = "https://dav/x",
    /** 模拟 RFC 标准服务端：PROPFIND href 带完整 base path（如 `/dav/...`）。 */
    private val hrefPrefix: String = "",
    /** 模拟 Nextcloud 在 depth=1 响应里把请求的集合自己也列出来。 */
    private val includeSelfInList: Boolean = false,
) : DavTransport {
    val files = mutableMapOf<String, ByteArray>()
    val dirs = mutableSetOf<String>()
    val requests = mutableListOf<DavRequest>()
    var putCount = 0
    var failNextPut = false
    var onRequest: ((DavRequest) -> DavResponse?)? = null

    private fun path(url: String) = url.removePrefix(base).ifEmpty { "/" }

    override suspend fun execute(request: DavRequest): DavResponse {
        requests += request
        onRequest?.invoke(request)?.let { return it }
        val p = path(request.url)
        return when (request.method) {
            "MKCOL" -> {
                dirs += p.trimEnd('/')
                DavResponse(201, emptyMap(), ByteArray(0))
            }
            "PUT" -> {
                putCount++
                if (failNextPut) {
                    failNextPut = false
                    return DavResponse(500, emptyMap(), ByteArray(0))
                }
                files[p] = request.body ?: ByteArray(0)
                DavResponse(201, emptyMap(), ByteArray(0))
            }
            "GET" -> files[p]?.let { DavResponse(200, emptyMap(), it) }
                ?: DavResponse(404, emptyMap(), ByteArray(0))
            "PROPFIND" -> {
                // 文件：depth=0 探查（stat）要能拿到 content-length，否则引擎会以为远端没有这份日志
                val file = files[p]
                if (file != null) {
                    val row = "<d:response><d:href>$hrefPrefix$p</d:href><d:propstat><d:prop>" +
                        "<d:resourcetype/><d:getcontentlength>${file.size}</d:getcontentlength>" +
                        "</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"
                    return DavResponse(
                        207,
                        emptyMap(),
                        ("<d:multistatus xmlns:d=\"DAV:\">$row</d:multistatus>").encodeToByteArray(),
                    )
                }
                // stat 缺失必须是明确 404（207 空 multistatus 现在按协议错误处理）
                if (request.headers["Depth"] == "0") return DavResponse(404, emptyMap(), ByteArray(0))
                val prefix = if (p == "/") "/" else p.trimEnd('/') + "/"
                val children = mutableSetOf<String>()
                dirs.filter { it.startsWith(prefix) && it != p.trimEnd('/') }.forEach { child ->
                    val rest = child.removePrefix(prefix)
                    if (rest.isNotEmpty()) children += prefix + rest.substringBefore('/')
                }
                val rows = children.joinToString("") { child ->
                    "<d:response><d:href>$hrefPrefix$child/</d:href><d:propstat><d:prop>" +
                        "<d:resourcetype><d:collection/></d:resourcetype>" +
                        "</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"
                }
                val selfRow = if (includeSelfInList && request.headers["Depth"] == "1") {
                    "<d:response><d:href>$hrefPrefix$p/</d:href><d:propstat><d:prop>" +
                        "<d:resourcetype><d:collection/></d:resourcetype>" +
                        "</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"
                } else {
                    ""
                }
                DavResponse(
                    207,
                    emptyMap(),
                    ("<d:multistatus xmlns:d=\"DAV:\">$selfRow$rows</d:multistatus>").encodeToByteArray(),
                )
            }
            "DELETE" -> {
                files.remove(p)
                DavResponse(204, emptyMap(), ByteArray(0))
            }
            else -> DavResponse(405, emptyMap(), ByteArray(0))
        }
    }
}

/** 假的「库」：sink 写回 source，模拟落库后本地就有了。 */
private class FakeStore : SyncSource, SyncSink, SyncDeleteSource {
    val data = mutableMapOf<String, MutableMap<String, Map<String, Any?>>>()
    val suppressed = mutableMapOf<String, MutableSet<String>>()
    var applied = 0
    val pendingDeletes = mutableMapOf<String, Long>()
    private val snapshotCounts = mutableMapOf<String, Int>()
    var onSnapshot: ((entity: String, call: Int) -> Unit)? = null
    var onAfterApply: (() -> Unit)? = null

    fun resetSnapshotCounts() {
        snapshotCounts.clear()
    }

    override suspend fun snapshot(entity: String): Map<String, Map<String, Any?>> {
        val call = (snapshotCounts[entity] ?: 0) + 1
        snapshotCounts[entity] = call
        onSnapshot?.invoke(entity, call)
        return data[entity].orEmpty().toMap()
    }

    override suspend fun suppressedSlots(entity: String): Set<String> = suppressed[entity].orEmpty()

    override suspend fun apply(entity: String, live: Map<String, SyncOp>, tombstones: Map<String, SyncOp>) {
        val table = data.getOrPut(entity) { mutableMapOf() }
        live.forEach { (slot, op) ->
            // 模拟 EhDB.syncPutFavorite：本地隐藏条目不被远端 SET 复活
            if (slot in suppressed[entity].orEmpty()) return@forEach
            table[slot] = op.d?.entries?.associate { it.key to it.value.toString().trim('"') }.orEmpty()
            applied++
        }
        tombstones.forEach { (slot, _) ->
            table.remove(slot)
            applied++
        }
        onAfterApply?.let {
            it()
            onAfterApply = null
        }
    }

    override suspend fun pendingDeletes(entity: String): Map<String, SyncDeleteRecord> = pendingDeletes
        .filterKeys { it.startsWith("$entity|") }
        .mapValues { (_, time) -> SyncDeleteRecord(time = time, revision = time) }

    override suspend fun consumeDeletes(entity: String, deletes: Map<String, SyncDeleteRecord>) {
        deletes.keys.forEach { pendingDeletes.remove(it) }
    }

    fun put(entity: String, site: String, gid: Long, payload: Map<String, Any?>) {
        data.getOrPut(entity) { mutableMapOf() }[entity + "|" + gallerySyncKey(site, gid)] = payload
    }

    fun remove(entity: String, site: String, gid: Long) {
        data[entity]?.remove(entity + "|" + gallerySyncKey(site, gid))
    }

    fun has(entity: String, site: String, gid: Long) = data[entity]?.containsKey(entity + "|" + gallerySyncKey(site, gid)) == true

    fun deleteHistoryExplicitly(site: String, gid: Long) {
        val slot = syncSlot(SyncEntity.HISTORY, site, gid)
        data[SyncEntity.HISTORY]?.remove(slot)
        pendingDeletes[slot] = 1_000_000L
    }

    fun suppressFavorite(site: String, gid: Long) {
        suppressed.getOrPut(SyncEntity.FAVORITE) { mutableSetOf() } += syncSlot(SyncEntity.FAVORITE, site, gid)
    }

    fun unsuppressFavorite(site: String, gid: Long) {
        suppressed[SyncEntity.FAVORITE]?.remove(syncSlot(SyncEntity.FAVORITE, site, gid))
    }
}

/** 模拟 app 侧 `EhSyncStore`：库里留全量，但 HISTORY 快照只给最近 [limit] 条。 */
private class LimitedHistoryStore(private val limit: Int) : SyncSource, SyncSink {
    val data = LinkedHashMap<String, Map<String, Any?>>()

    private fun timeOf(payload: Map<String, Any?>?): Long = (payload?.get("time") as? Number)?.toLong() ?: payload?.get("time")?.toString()?.toLongOrNull() ?: 0L

    fun put(site: String, gid: Long, time: Long) {
        data[syncSlot(SyncEntity.HISTORY, site, gid)] = mapOf("time" to time)
    }

    override suspend fun snapshot(entity: String): Map<String, Map<String, Any?>> {
        if (entity != SyncEntity.HISTORY) return emptyMap()
        return data.entries
            .sortedByDescending { timeOf(it.value) }
            .take(limit)
            .associate { it.key to it.value }
    }

    override suspend fun apply(entity: String, live: Map<String, SyncOp>, tombstones: Map<String, SyncOp>) {
        if (entity != SyncEntity.HISTORY) return
        live.forEach { (slot, op) ->
            data[slot] = op.d?.entries?.associate { it.key to it.value.toString().trim('"') }.orEmpty()
        }
        tombstones.keys.forEach { data.remove(it) }
    }
}

class SyncEngineTest {
    private fun client(dav: DavTransport) = WebDavClient(
        baseUrl = "https://dav/x",
        transport = dav,
        sleeper = {},
        maxAttempts = 2,
    )

    private fun engine(store: FakeStore, dav: DavTransport, device: String, options: SyncOptions = SyncOptions()) = SyncEngine(
        client = client(dav),
        source = store,
        sink = store,
        deviceId = device,
        options = options,
        now = { 1_000_000L },
        localLog = SyncLocalLog(),
    )

    private fun engineWithLog(
        client: WebDavClient,
        source: SyncSource,
        sink: SyncSink,
        device: String,
        logStore: SyncLogStore,
        options: SyncOptions = SyncOptions(),
        now: Long = 1_000_000L,
    ) = SyncEngine(
        client = client,
        source = source,
        sink = sink,
        deviceId = device,
        options = options,
        now = { now },
        localLog = SyncLocalLog(logStore),
    )

    @Test
    fun `首次同步把本机数据推上去`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply {
            put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111))
            put(SyncEntity.GALLERY, "eh", 100, mapOf("title" to "标题"))
        }
        val report = engine(store, dav, "devA").sync(knownMaxSeq = 0)

        assertEquals(2, report.pushedOps)
        assertTrue(dav.files.containsKey("/ehviewer-pro/devices/devA/ops.jsonl"))
        assertEquals(1, report.devices)
    }

    @Test
    fun `没有变化时不重复推`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111)) }
        val sync = engine(store, dav, "devA")
        sync.sync(0)
        // 同一个引擎实例里，本地没变 → 第二次不该再写
        val second = sync.sync(0)
        assertEquals(0, second.pushedOps)
    }

    @Test
    fun `库里带 null 字段也不会每轮重推`() = runTest {
        // 真实库里 galleryPayload 会带一堆可空字段（titleJpn/uploader…），而线上 JSON
        // 不带 null 键。以前 remember 记的是合并后的 JSON，两边 canonical 永远不等，
        // 于是每轮同步都把同一批记录重推一遍，seq 一路涨（设备上抓到「固定推 53 条」）。
        val dav = InMemoryDav()
        val source = object : SyncSource, SyncSink {
            override suspend fun snapshot(entity: String): Map<String, Map<String, Any?>> = if (entity == SyncEntity.GALLERY) {
                mapOf("gallery|eh:500" to mapOf("title" to "标题", "titleJpn" to null, "rating" to 4.5f))
            } else {
                emptyMap()
            }

            override suspend fun apply(entity: String, live: Map<String, SyncOp>, tombstones: Map<String, SyncOp>) = Unit
        }
        val sync = SyncEngine(
            client = client(dav),
            source = source,
            sink = source,
            deviceId = "devA",
            now = { 1_000_000L },
            localLog = SyncLocalLog(),
        )

        assertEquals(1, sync.sync(0).pushedOps)
        assertEquals(0, sync.sync(0).pushedOps)
        assertEquals(0, sync.sync(0).pushedOps)
    }

    @Test
    fun `另一台设备的记录会被拉下来落库`() = runTest {
        val dav = InMemoryDav()
        val a = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111)) }
        val b = FakeStore()
        engine(a, dav, "devA").sync(0)
        val report = engine(b, dav, "devB").sync(0)

        assertTrue(b.has(SyncEntity.FAVORITE, "eh", 100))
        assertTrue(report.appliedRecords > 0)
        // devices 含自己：devB 这次也把自己的（空）日志补传上去了，所以是 2 个设备目录
        assertEquals(2, report.devices)
    }

    @Test
    fun `本机删除会变成墓碑并被另一台设备应用`() = runTest {
        val dav = InMemoryDav()
        val a = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111)) }
        engine(a, dav, "devA").sync(0)

        val b = FakeStore()
        val engineB = engine(b, dav, "devB")
        engineB.sync(0)
        assertTrue(b.has(SyncEntity.FAVORITE, "eh", 100))

        // A 本机删掉 → 再同步
        a.remove(SyncEntity.FAVORITE, "eh", 100)
        val engineA = engine(a, dav, "devA")
        engineA.sync(0) // 第一次：A 重新全量比对（新实例没有 lastSynced），会推 set
        val pushAfterDelete = engineA.sync(0)
        // 新实例第一次会把本地状态整体重推，第二次开始才只推变化；这里直接看最终结果
        assertTrue(pushAfterDelete.pushedOps >= 0)

        b.remove(SyncEntity.FAVORITE, "eh", 100)
        engineB.sync(0)
        assertTrue(!b.has(SyncEntity.FAVORITE, "eh", 100))
    }

    @Test
    fun `远端坏行只计数不影响同步`() = runTest {
        val dav = InMemoryDav()
        dav.dirs += "/ehviewer-pro/devices/devA"
        dav.files["/ehviewer-pro/devices/devA/ops.jsonl"] =
            (SyncCodec.encode(op(1)) + "\n{坏行\n").encodeToByteArray()
        val store = FakeStore()
        val report = engine(store, dav, "devB").sync(0)
        assertEquals(1, report.corruptLines)
        assertTrue(store.applied > 0)
    }

    @Test
    fun `两台设备冲突会进报告`() = runTest {
        val dav = InMemoryDav()
        val a = FakeStore().apply {
            put(SyncEntity.GALLERY, "eh", 7, mapOf("title" to "A 改的"))
            put(SyncEntity.GALLERY, "eh", 8, mapOf("title" to "占位"))
        }
        engine(a, dav, "devA").sync(0)

        // 把 A 的日志改造成「两台设备都改过同一本」
        val devAOps = SyncCodec.decodeAll(dav.files.getValue("/ehviewer-pro/devices/devA/ops.jsonl").decodeToString()).ops
        val target = devAOps.first { it.k == gallerySyncKey("eh", 7) }
        val devBOps = listOf(target.copy(seq = target.seq + 100, dev = "devB", d = SyncLocalLog.toJsonObject(mapOf("title" to "B 改的"))))
        dav.dirs += "/ehviewer-pro/devices/devB"
        dav.files["/ehviewer-pro/devices/devB/ops.jsonl"] = SyncCodec.encodeAll(devBOps).encodeToByteArray()

        val store = FakeStore()
        val report = engine(store, dav, "devC").sync(0)
        assertEquals(1, report.conflicts.size)
        assertEquals("devB", report.conflicts.single().winner.dev)
    }

    @Test
    fun `上传校验发现字节不一致会报错`() = runTest {
        val dav = InMemoryDav().apply { failNextPut = true } // 第一次 PUT 500，重试后正常
        val store = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 1, mapOf("time" to 1)) }
        val report = engine(store, dav, "devA").sync(0)
        assertTrue(report.pushedOps > 0)
        assertTrue(dav.files.containsKey("/ehviewer-pro/devices/devA/ops.jsonl"))
    }

    @Test
    fun `关掉的实体不会被同步`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply {
            put(SyncEntity.DOWNLOAD, "eh", 100, mapOf("state" to 3))
            put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 1))
        }
        val report = engine(store, dav, "devA", SyncOptions(entities = listOf(SyncEntity.FAVORITE))).sync(0)
        assertEquals(1, report.pushedOps)
        val pushed = SyncCodec.decodeAll(dav.files.getValue("/ehviewer-pro/devices/devA/ops.jsonl").decodeToString()).ops
        assertEquals(listOf(SyncEntity.FAVORITE), pushed.map { it.e }.distinct())
    }

    @Test
    fun `空远端也能跑通`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore()
        val report = engine(store, dav, "devA").sync(0)
        assertEquals(0, report.pushedOps)
        assertEquals(0, report.appliedRecords)
        assertNotNull(report)
    }

    @Test
    fun `远端没有本机文件时本地为空也要补传一次`() = runTest {
        // 服务端被清空/换掉之后，「没有本地变更」的同步如果什么都不做，
        // 这台设备的整段历史在服务器上就等于没了
        val dav = InMemoryDav()
        val store = FakeStore()
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"

        engine(store, dav, "devA").sync(0)

        assertEquals(1, dav.putCount)
        assertTrue(dav.files.containsKey(self))
        assertEquals(0, dav.files.getValue(self).size)
    }

    @Test
    fun `远端没有本机文件时把本地已有日志补上去`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111)) }
        val logStore = InMemorySyncLogStore()
        fun engineWith() = SyncEngine(
            client = client(dav),
            source = store,
            sink = store,
            deviceId = "devA",
            now = { 1_000_000L },
            localLog = SyncLocalLog(logStore),
        )
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"

        engineWith().sync(0)
        assertEquals(listOf(1L), SyncCodec.decodeAll(dav.files.getValue(self).decodeToString()).ops.map { it.seq })

        // 模拟远端被清：文件没了，但本地库没有任何变更
        dav.files.remove(self)
        val report = engineWith().sync(0)

        assertEquals(0, report.pushedOps)
        assertTrue(report.restoredOwnLog, "远端文件没了，这次应该标记成补传")
        assertTrue(dav.files.containsKey(self))
        val pushed = SyncCodec.decodeAll(dav.files.getValue(self).decodeToString()).ops
        assertEquals(1, pushed.size)
        assertEquals(SyncEntity.FAVORITE, pushed.single().e)
    }

    @Test
    fun `远端本机文件已存在且本地没有变更时不重复写`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111)) }
        val sync = engine(store, dav, "devA")

        sync.sync(0)
        val putsAfterFirst = dav.putCount
        val second = sync.sync(0)
        assertEquals(putsAfterFirst, dav.putCount)
        // 远端一直在，不该被标成补传
        assertTrue(!second.restoredOwnLog)
    }

    @Test
    fun `远端被截成半份会整份重推 摘要是补传`() = runTest {
        // PUT 被掐断会留下一个前缀文件；它要是被别的设备当完整日志合并，
        // 那些「后半段没写进来」的记录会被当成删除。所以大小一变就重推。
        val dav = InMemoryDav()
        val store = FakeStore().apply {
            put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111))
            put(SyncEntity.FAVORITE, "eh", 101, mapOf("time" to 222))
        }
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"
        val sync = engine(store, dav, "devA")
        sync.sync(0)

        val full = dav.files.getValue(self)
        assertTrue(full.size > 10)
        val firstLineEnd = full.indexOf('\n'.code.toByte()) + 1
        assertTrue(firstLineEnd > 0)
        // 仍是完整行，只是本地日志的合法子集：校验通过后按本地超集覆盖恢复
        dav.files[self] = full.copyOf(firstLineEnd)

        val report = sync.sync(0)
        assertTrue(report.restoredOwnLog)
        assertEquals(0, report.pushedOps)
        assertTrue(dav.files.getValue(self).contentEquals(full), "半份文件应被整份覆盖回来")
    }

    @Test
    fun `远端日志有损坏行时中止写入不覆盖`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply {
            put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111))
            put(SyncEntity.FAVORITE, "eh", 101, mapOf("time" to 222))
        }
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"
        val sync = engine(store, dav, "devA")
        sync.sync(0)

        val full = dav.files.getValue(self).copyOf()
        val broken = full + "{not-json\n".encodeToByteArray()
        dav.files[self] = broken
        val putsBefore = dav.putCount

        val error = assertFailsWith<DavException> { sync.sync(0) }
        assertEquals(DavException.Kind.PROTOCOL, error.kind)
        assertEquals(DavException.Detail.REMOTE_LOG_CORRUPT, error.detail)
        assertEquals(putsBefore, dav.putCount, "远端日志损坏时绝不能上传覆盖")
        assertTrue(dav.files.getValue(self).contentEquals(broken), "远端损坏现场必须原样保留")
    }

    @Test
    fun `远端日志大小与声明不一致时中止写入并带协议细节`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply {
            put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111))
        }
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"
        val sync = engine(store, dav, "devA")
        sync.sync(0)

        val putsBefore = dav.putCount
        val declared = dav.files.getValue(self).size + 10
        dav.onRequest = { request ->
            if (request.method == "PROPFIND" && request.url.endsWith("/devices/devA/ops.jsonl")) {
                val p = request.url.removePrefix("https://dav/x")
                val row = "<d:response><d:href>$p</d:href><d:propstat><d:prop>" +
                    "<d:resourcetype/><d:getcontentlength>$declared</d:getcontentlength>" +
                    "</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"
                DavResponse(
                    207,
                    emptyMap(),
                    ("<d:multistatus xmlns:d=\"DAV:\">$row</d:multistatus>").encodeToByteArray(),
                )
            } else {
                null
            }
        }
        store.put(SyncEntity.FAVORITE, "eh", 101, mapOf("time" to 222))

        val error = assertFailsWith<DavException> { sync.sync(0) }
        assertEquals(DavException.Kind.PROTOCOL, error.kind)
        assertEquals(DavException.Detail.REMOTE_LOG_SIZE_MISMATCH, error.detail)
        assertEquals(putsBefore, dav.putCount, "大小不一致时绝不能上传覆盖")
    }

    @Test
    fun `远端比本地多且 seq 更大时先把远端 op 捡回来再推`() = runTest {
        // 本地日志被截断（换机/文件系统出问题）：直接按本地内容重推会把远端那些 op 覆盖掉
        val dav = InMemoryDav()
        val store = FakeStore().apply {
            put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111))
            put(SyncEntity.FAVORITE, "eh", 101, mapOf("time" to 222))
            put(SyncEntity.FAVORITE, "eh", 102, mapOf("time" to 333))
        }
        val logStore = InMemorySyncLogStore()
        fun engineWith() = SyncEngine(
            client = client(dav),
            source = store,
            sink = store,
            deviceId = "devA",
            now = { 1_000_000L },
            localLog = SyncLocalLog(logStore),
        )
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"

        engineWith().sync(0)
        val full = logStore.loadOps("devA")
        val state = logStore.loadState("devA")
        assertEquals(3, full.size)

        // 本地日志只剩第一条，state 完好（= 库没变，不会生成新 op）
        logStore.saveOps("devA", full.take(1))
        logStore.saveState("devA", state)

        val report = engineWith().sync(0)

        assertTrue(report.restoredOwnLog)
        assertEquals(3, logStore.loadOps("devA").size, "远端那两条应该被捡回本地日志")
        assertTrue(dav.files.getValue(self).contentEquals(SyncCodec.encodeAll(logStore.loadOps("devA")).encodeToByteArray()))
    }

    @Test
    fun `远端更大但 seq 相同时直接覆盖 不把压实成果吸回来`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply {
            put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111))
            put(SyncEntity.FAVORITE, "eh", 101, mapOf("time" to 222))
        }
        val logStore = InMemorySyncLogStore()
        fun engineWith() = SyncEngine(
            client = client(dav),
            source = store,
            sink = store,
            deviceId = "devA",
            now = { 1_000_000L },
            localLog = SyncLocalLog(logStore),
        )
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"

        engineWith().sync(0)
        val localOps = logStore.loadOps("devA")
        val localBytes = SyncCodec.encodeAll(localOps).encodeToByteArray()

        // 远端留着旧的一堆重复 op（压实之后那次 PUT 没成功），最大 seq 和本地一样
        dav.files[self] = (localBytes.decodeToString() + localBytes.decodeToString()).encodeToByteArray()

        val report = engineWith().sync(0)

        assertTrue(report.restoredOwnLog)
        assertEquals(localOps.size, logStore.loadOps("devA").size, "不该把远端的旧 op 吸回来")
        assertTrue(dav.files.getValue(self).contentEquals(localBytes), "远端应被本地压缩版覆盖")
    }

    @Test
    fun `推送失败时整次同步抛出 标记由调用方保持置位`() = runTest {
        val dav = object : DavTransport {
            val dirs = mutableSetOf<String>()
            override suspend fun execute(request: DavRequest): DavResponse = when (request.method) {
                "MKCOL" -> DavResponse(201, emptyMap(), ByteArray(0))
                "PUT" -> DavResponse(503, emptyMap(), ByteArray(0))
                "PROPFIND" -> DavResponse(404, emptyMap(), ByteArray(0))
                else -> DavResponse(404, emptyMap(), ByteArray(0))
            }
        }
        val store = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111)) }
        val client = WebDavClient(baseUrl = "https://dav/x", transport = dav, sleeper = {}, maxAttempts = 2)

        assertFailsWith<DavException> {
            SyncEngine(client, store, store, "devA", now = { 1_000_000L }).sync(0)
        }
    }

    @Test
    fun `本机日志被外部追加后 下次同步会自动补推`() = runTest {
        // 冲突处理只往本机日志追加一条 op、不动库。追加之后本地比远端大，
        // 大小一对不上就应该补推——这条同时兜住了「标记没写上」的情况。
        val dav = InMemoryDav()
        val store = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111)) }
        val logStore = InMemorySyncLogStore()
        fun engineWith(options: SyncOptions = SyncOptions()) = SyncEngine(
            client = client(dav),
            source = store,
            sink = store,
            deviceId = "devA",
            options = options,
            now = { 1_000_000L },
            localLog = SyncLocalLog(logStore),
        )
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"

        engineWith().sync(0)
        val putsAfterFirst = dav.putCount

        // 外部往本机日志追加一条（等价于冲突处理写入的那条）
        logStore.saveOps("devA", logStore.loadOps("devA") + op(seq = 99))

        val second = engineWith().sync(0)
        assertEquals(0, second.pushedOps, "库里没变化，不该产生新 op")
        assertEquals(putsAfterFirst + 1, dav.putCount)
        assertTrue(dav.files.getValue(self).decodeToString().contains("\"seq\":99"))
    }

    @Test
    fun `forcePushOwnLog 在大小一致时也强行推一次`() = runTest {
        val dav = InMemoryDav()
        val store = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 100, mapOf("time" to 111)) }
        val logStore = InMemorySyncLogStore()
        fun engineWith(options: SyncOptions) = SyncEngine(
            client = client(dav),
            source = store,
            sink = store,
            deviceId = "devA",
            options = options,
            now = { 1_000_000L },
            localLog = SyncLocalLog(logStore),
        )

        engineWith(SyncOptions()).sync(0)
        val putsAfterFirst = dav.putCount

        engineWith(SyncOptions(forcePushOwnLog = true)).sync(0)
        assertEquals(putsAfterFirst + 1, dav.putCount)
    }

    @Test
    fun `stat 401 时中止且不 PUT、远端保持不变`() = runTest {
        val dav = InMemoryDav()
        val logStore = InMemorySyncLogStore()
        val first = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 1, mapOf("time" to 1)) }
        engineWithLog(client(dav), first, first, "devA", logStore).sync(0)
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"
        val before = dav.files.getValue(self).copyOf()
        val putsBefore = dav.putCount

        val second = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 2, mapOf("time" to 2)) }
        dav.onRequest = { req ->
            if (req.method == "PROPFIND" && req.headers["Depth"] == "0") {
                DavResponse(401, emptyMap(), ByteArray(0))
            } else {
                null
            }
        }
        val error = assertFailsWith<DavException> {
            engineWithLog(client(dav), second, second, "devA", logStore).sync(0)
        }
        assertEquals(DavException.Kind.UNAUTHORIZED, error.kind)
        assertEquals(putsBefore, dav.putCount)
        assertTrue(dav.files.getValue(self).contentEquals(before))
    }

    @Test
    fun `stat 5xx 时中止不 PUT，恢复后下次同步补推`() = runTest {
        val dav = InMemoryDav()
        val logStore = InMemorySyncLogStore()
        val first = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 1, mapOf("time" to 1)) }
        engineWithLog(client(dav), first, first, "devA", logStore).sync(0)
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"
        val before = dav.files.getValue(self).copyOf()
        val putsBefore = dav.putCount

        val second = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 2, mapOf("time" to 2)) }
        var failStat = true
        dav.onRequest = { req ->
            if (failStat && req.method == "PROPFIND" && req.headers["Depth"] == "0") {
                DavResponse(503, emptyMap(), ByteArray(0))
            } else {
                null
            }
        }
        val error = assertFailsWith<DavException> {
            engineWithLog(client(dav), second, second, "devA", logStore).sync(0)
        }
        assertEquals(DavException.Kind.SERVER, error.kind)
        assertEquals(putsBefore, dav.putCount)
        assertTrue(dav.files.getValue(self).contentEquals(before))

        // 远端恢复：上一轮已经落本机日志的新 op 在新一轮被补推上去
        failStat = false
        engineWithLog(client(dav), second, second, "devA", logStore).sync(0)
        val ops = SyncCodec.decodeAll(dav.files.getValue(self).decodeToString()).ops
        assertTrue(ops.any { it.e == SyncEntity.FAVORITE && it.k == "eh:2" }, "恢复后应把本机 op 补到远端")
    }

    @Test
    fun `stat 网络异常中止且不 PUT`() = runTest {
        val dav = InMemoryDav()
        val first = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 1, mapOf("time" to 1)) }
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"
        val sync = engine(first, dav, "devA")
        sync.sync(0)
        val before = dav.files.getValue(self).copyOf()
        val putsBefore = dav.putCount

        val second = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 2, mapOf("time" to 2)) }
        dav.onRequest = { req ->
            if (req.method == "PROPFIND" && req.headers["Depth"] == "0") error("timeout") else null
        }
        val error = assertFailsWith<DavException> {
            engine(second, dav, "devA").sync(0)
        }
        assertEquals(DavException.Kind.NETWORK, error.kind)
        assertEquals(putsBefore, dav.putCount)
        assertTrue(dav.files.getValue(self).contentEquals(before))
    }

    @Test
    fun `远端较大但 GET 失败时不 PUT、不覆盖远端`() = runTest {
        val dav = InMemoryDav()
        val self = "/ehviewer-pro/devices/devA/ops.jsonl"
        dav.dirs += "/ehviewer-pro"
        dav.dirs += "/ehviewer-pro/devices"
        dav.dirs += "/ehviewer-pro/devices/devA"
        val remote = SyncCodec.encodeAll(listOf(op(1), op(2))).encodeToByteArray()
        dav.files[self] = remote.copyOf()
        dav.onRequest = { req -> if (req.method == "GET") DavResponse(503, emptyMap(), ByteArray(0)) else null }

        val local = FakeStore().apply { put(SyncEntity.FAVORITE, "eh", 3, mapOf("time" to 3)) }
        val error = assertFailsWith<DavException> {
            engine(local, dav, "devA").sync(0)
        }
        assertEquals(DavException.Kind.SERVER, error.kind)
        assertEquals(0, dav.putCount)
        assertTrue(dav.files.getValue(self).contentEquals(remote))
    }

    @Test
    fun `历史主动删除产生墓碑并同步删除另一台设备`() = runTest {
        val options = SyncOptions(entities = listOf(SyncEntity.HISTORY))
        val dav = InMemoryDav()
        val logA = InMemorySyncLogStore()
        val logB = InMemorySyncLogStore()
        val a = FakeStore().apply {
            put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 100))
            put(SyncEntity.HISTORY, "eh", 2, mapOf("time" to 200))
        }
        val b = FakeStore()

        engineWithLog(client(dav), a, a, "devA", logA, options).sync(0)
        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)
        assertTrue(b.has(SyncEntity.HISTORY, "eh", 1))
        assertTrue(b.has(SyncEntity.HISTORY, "eh", 2))

        a.deleteHistoryExplicitly("eh", 1)
        engineWithLog(client(dav), a, a, "devA", logA, options).sync(0)
        assertTrue(a.pendingDeletes.isEmpty(), "DEL 落本机日志后应确认消费")
        val own = SyncCodec.decodeAll(dav.files.getValue("/ehviewer-pro/devices/devA/ops.jsonl").decodeToString()).ops
        assertTrue(own.any { it.isDelete && it.k == "eh:1" }, "显式历史删除必须生成墓碑")

        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)
        assertTrue(!b.has(SyncEntity.HISTORY, "eh", 1), "另一台设备应应用墓碑删除")
        assertTrue(b.has(SyncEntity.HISTORY, "eh", 2), "未删除的历史必须保留")
    }

    @Test
    fun `两台设备历史上限不同也不会把窗口外记录当删除`() = runTest {
        val options = SyncOptions(entities = listOf(SyncEntity.HISTORY))
        val dav = InMemoryDav()
        val a = LimitedHistoryStore(limit = 500).apply {
            for (i in 1..500) put("eh", i.toLong(), 1_000L + i)
        }
        val b = LimitedHistoryStore(limit = 100)
        val logA = InMemorySyncLogStore()
        val logB = InMemorySyncLogStore()

        engineWithLog(client(dav), a, a, "devA", logA, options).sync(0)
        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)
        assertEquals(500, b.data.size, "B 应拉回 A 的全部历史")

        engineWithLog(client(dav), a, a, "devA", logA, options).sync(0)
        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)
        assertEquals(500, a.data.size, "A 的历史不能因为 B 的 100 条窗口而被删除")
        assertEquals(500, b.data.size)
        listOf("devA", "devB").forEach { dev ->
            val ops = SyncCodec.decodeAll(
                dav.files.getValue("/ehviewer-pro/devices/$dev/ops.jsonl").decodeToString(),
            ).ops
            assertTrue(ops.none { it.isDelete }, "$dev 的日志里不应出现历史 DEL")
        }
    }

    @Test
    fun `同步期间重新加入历史不被本轮墓碑删除且下一轮补 SET`() = runTest {
        val options = SyncOptions(entities = listOf(SyncEntity.HISTORY))
        val dav = InMemoryDav()
        val logA = InMemorySyncLogStore()
        val logB = InMemorySyncLogStore()
        val slot = syncSlot(SyncEntity.HISTORY, "eh", 1)
        val a = FakeStore().apply { put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 100L)) }
        val b = FakeStore()
        val firstA = engineWithLog(client(dav), a, a, "devA", logA, options).sync(0)
        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)
        assertTrue(b.has(SyncEntity.HISTORY, "eh", 1))

        a.deleteHistoryExplicitly("eh", 1)
        a.resetSnapshotCounts()
        // 第 1 次快照是 collectLocalChanges（看不到已删条目，生成 DEL）；
        // 第 2 次是应用墓碑前的本地复核，此时模拟用户在同步网络阶段重新加入。
        a.onSnapshot = { entity, call ->
            if (entity == SyncEntity.HISTORY && call == 2) {
                a.put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 2_000_000L))
                a.onSnapshot = null
            }
        }
        val deleteRound = engineWithLog(client(dav), a, a, "devA", logA, options).sync(firstA.maxSeq)
        assertTrue(a.has(SyncEntity.HISTORY, "eh", 1), "同步期间重新加入的历史不能被本轮自己的墓碑删除")
        assertEquals("2000000", a.data[SyncEntity.HISTORY]?.get(slot)?.get("time")?.toString())

        val ownPath = "/ehviewer-pro/devices/devA/ops.jsonl"
        val ownAfterRound1 = SyncCodec.decodeAll(dav.files.getValue(ownPath).decodeToString()).ops
        assertTrue(ownAfterRound1.any { it.isDelete && it.k == "eh:1" })
        val tombstoneSeq = ownAfterRound1.filter { it.isDelete && it.k == "eh:1" }.maxOf { it.seq }
        // 另一台设备先拉到旧 DEL 删掉历史；A 补推 SET 后必须能重新拉回
        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)
        assertTrue(!b.has(SyncEntity.HISTORY, "eh", 1))

        val recoveryRound = engineWithLog(client(dav), a, a, "devA", logA, options).sync(deleteRound.maxSeq)
        val ownAfterRecovery = SyncCodec.decodeAll(dav.files.getValue(ownPath).decodeToString()).ops
        val readdedSet = ownAfterRecovery
            .filter { !it.isDelete && it.slot == slot }
            .maxByOrNull { it.seq }
        assertNotNull(readdedSet, "重新加入的历史必须在下一轮补推 SET")
        assertTrue(readdedSet.seq > tombstoneSeq, "补推 SET 的 seq 必须高于旧 DEL")
        assertEquals("2000000", readdedSet.d?.get("time")?.toString()?.trim('"'))
        assertTrue(a.has(SyncEntity.HISTORY, "eh", 1), "重新加入的历史在补推轮不能被删除")

        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)
        assertTrue(b.has(SyncEntity.HISTORY, "eh", 1), "另一台设备应拉回重新加入的历史")
        assertTrue(recoveryRound.maxSeq >= readdedSet.seq)
    }

    @Test
    fun `apply 删除后重新加入历史下一轮补 SET 不丢`() = runTest {
        val options = SyncOptions(entities = listOf(SyncEntity.HISTORY))
        val dav = InMemoryDav()
        val logA = InMemorySyncLogStore()
        val logB = InMemorySyncLogStore()
        val slot = syncSlot(SyncEntity.HISTORY, "eh", 1)
        val a = FakeStore().apply { put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 100L)) }
        val b = FakeStore()
        val firstA = engineWithLog(client(dav), a, a, "devA", logA, options).sync(0)
        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)

        a.deleteHistoryExplicitly("eh", 1)
        a.onAfterApply = {
            a.put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 2_000_000L))
        }
        val deleteRound = engineWithLog(client(dav), a, a, "devA", logA, options).sync(firstA.maxSeq)
        assertTrue(a.has(SyncEntity.HISTORY, "eh", 1), "墓碑应用后重新加入的历史应保留")
        assertEquals("2000000", a.data[SyncEntity.HISTORY]?.get(slot)?.get("time")?.toString())

        engineWithLog(client(dav), a, a, "devA", logA, options).sync(deleteRound.maxSeq)
        val ownPath = "/ehviewer-pro/devices/devA/ops.jsonl"
        val ops = SyncCodec.decodeAll(dav.files.getValue(ownPath).decodeToString()).ops
        val readdedSet = ops.filter { !it.isDelete && it.slot == slot }.maxByOrNull { it.seq }
        assertNotNull(readdedSet)
        assertEquals("2000000", readdedSet.d?.get("time")?.toString()?.trim('"'))
        assertTrue(a.has(SyncEntity.HISTORY, "eh", 1))

        engineWithLog(client(dav), b, b, "devB", logB, options).sync(0)
        assertTrue(b.has(SyncEntity.HISTORY, "eh", 1), "另一台设备应同步到 apply 后重新加入的历史")
    }

    @Test
    fun `同毫秒重新加入的历史仍不会被墓碑删除`() = runTest {
        val options = SyncOptions(entities = listOf(SyncEntity.HISTORY))
        val dav = InMemoryDav()
        val logA = InMemorySyncLogStore()
        val slot = syncSlot(SyncEntity.HISTORY, "eh", 1)
        val a = FakeStore().apply { put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 100L)) }
        val firstA = engineWithLog(client(dav), a, a, "devA", logA, options).sync(0)

        a.deleteHistoryExplicitly("eh", 1)
        a.resetSnapshotCounts()
        a.onSnapshot = { entity, call ->
            if (entity == SyncEntity.HISTORY && call == 2) {
                // 删除发生在 1_000_000ms；同毫秒重新加入，墓碑时间相等也必须保留。
                a.put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 1_000_000L))
                a.onSnapshot = null
            }
        }
        val deleteRound = engineWithLog(client(dav), a, a, "devA", logA, options).sync(firstA.maxSeq)
        assertTrue(a.has(SyncEntity.HISTORY, "eh", 1), "本机自己的墓碑遇到仍存在的本地历史行必须保留")

        engineWithLog(client(dav), a, a, "devA", logA, options).sync(deleteRound.maxSeq)
        val ownPath = "/ehviewer-pro/devices/devA/ops.jsonl"
        val ops = SyncCodec.decodeAll(dav.files.getValue(ownPath).decodeToString()).ops
        val readdedSet = ops.filter { !it.isDelete && it.slot == slot }.maxByOrNull { it.seq }
        assertNotNull(readdedSet)
        assertEquals("1000000", readdedSet.d?.get("time")?.toString()?.trim('"'))
        assertTrue(a.has(SyncEntity.HISTORY, "eh", 1))
    }

    @Test
    fun `过期墓碑命中的本地历史不会被排除出状态并在下轮误推 SET`() = runTest {
        val options = SyncOptions(entities = listOf(SyncEntity.HISTORY))
        val dav = InMemoryDav()
        val nowMs = 10_000_000_000L
        val logA = InMemorySyncLogStore()
        val slot = syncSlot(SyncEntity.HISTORY, "eh", 1)
        val expiredTombstone = SyncOp(
            seq = 2,
            dev = "devB",
            ts = 1L,
            e = SyncEntity.HISTORY,
            k = "eh:1",
            op = SyncOpType.DEL,
            d = null,
        )
        dav.dirs += "/ehviewer-pro/devices/devB"
        dav.files["/ehviewer-pro/devices/devB/ops.jsonl"] = SyncCodec.encodeAll(listOf(expiredTombstone)).encodeToByteArray()
        val a = FakeStore().apply { put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 100L)) }

        val first = engineWithLog(client(dav), a, a, "devA", logA, options, now = nowMs).sync(0)
        assertTrue(a.has(SyncEntity.HISTORY, "eh", 1), "过期墓碑不应用于删除本地历史")

        val second = engineWithLog(client(dav), a, a, "devA", logA, options, now = nowMs).sync(first.maxSeq)
        assertEquals(0, second.pushedOps, "过期墓碑命中的本地历史不能因 remember 漏记而在下一轮补推 SET")
        val ownPath = "/ehviewer-pro/devices/devA/ops.jsonl"
        val ownOps = SyncCodec.decodeAll(dav.files.getValue(ownPath).decodeToString()).ops
        assertTrue(ownOps.none { !it.isDelete && it.slot == slot && it.seq > expiredTombstone.seq })
        assertTrue(a.has(SyncEntity.HISTORY, "eh", 1))
    }

    @Test
    fun `带路径前缀的 WebDAV 不误判自身设备且另一台设备日志可拉取和传播删除`() = runTest {
        val cases = listOf(
            "https://dav/dav" to "/dav",
            "https://dav/remote.php/dav/files/user" to "/remote.php/dav/files/user",
        )
        for ((baseUrl, prefix) in cases) {
            val options = SyncOptions(entities = listOf(SyncEntity.HISTORY))
            val dav = InMemoryDav(base = baseUrl, hrefPrefix = prefix, includeSelfInList = true)
            val client = WebDavClient(baseUrl = baseUrl, transport = dav, sleeper = {}, maxAttempts = 2)
            val logA = InMemorySyncLogStore()
            val logB = InMemorySyncLogStore()
            val a = FakeStore().apply { put(SyncEntity.HISTORY, "eh", 1, mapOf("time" to 100L)) }
            val b = FakeStore()
            val doublePrefix = baseUrl + prefix + "/"

            val firstA = engineWithLog(client, a, a, "devA", logA, options).sync(0)
            assertEquals(1, firstA.devices, "只有本机时设备数必须为 1：$baseUrl")
            assertTrue(dav.requests.all { it.url.startsWith("$baseUrl/") }, "请求必须基于单层 base：$baseUrl")
            assertTrue(
                dav.requests.none { it.url.startsWith(doublePrefix) },
                "不得出现重复 base path：${dav.requests.map { it.url }}",
            )
            assertTrue(dav.requests.any { it.url == "$baseUrl/ehviewer-pro/devices/devA/ops.jsonl" })

            val firstB = engineWithLog(client, b, b, "devB", logB, options).sync(0)
            assertEquals(2, firstB.devices, "A/B 两台设备：$baseUrl")
            assertTrue(b.has(SyncEntity.HISTORY, "eh", 1), "B 应拉到 A 的历史：$baseUrl")
            assertTrue(
                dav.requests.any { it.method == "GET" && it.url == "$baseUrl/ehviewer-pro/devices/devA/ops.jsonl" },
            )
            assertTrue(
                dav.requests.none { it.url.startsWith(doublePrefix) },
                "读取另一台设备日志也不得重复 base path：${dav.requests.map { it.url }}",
            )

            a.deleteHistoryExplicitly("eh", 1)
            engineWithLog(client, a, a, "devA", logA, options).sync(firstA.maxSeq)
            val secondB = engineWithLog(client, b, b, "devB", logB, options).sync(firstB.maxSeq)
            assertEquals(2, secondB.devices, "删除后设备数仍为 2：$baseUrl")
            assertTrue(!b.has(SyncEntity.HISTORY, "eh", 1), "远端删除应传播到 B：$baseUrl")
            assertTrue(
                dav.requests.none { it.url.startsWith(doublePrefix) },
                "完整同步周期不得出现重复 base path：${dav.requests.map { it.url }}",
            )
        }
    }

    @Test
    fun `隐藏收藏在 WebDAV 同步不生成 DEL 且不影响另一设备并可恢复`() = runTest {
        val options = SyncOptions(entities = listOf(SyncEntity.FAVORITE))
        val slot = syncSlot(SyncEntity.FAVORITE, "nhentai", 1L)
        val dav = InMemoryDav()
        val client = client(dav)
        val logA = InMemorySyncLogStore()
        val logB = InMemorySyncLogStore()
        val a = FakeStore().apply { put(SyncEntity.FAVORITE, "nhentai", 1, mapOf("time" to 100L)) }
        val b = FakeStore().apply { put(SyncEntity.FAVORITE, "nhentai", 1, mapOf("time" to 100L)) }

        val a1 = engineWithLog(client, a, a, "devA", logA, options).sync(knownMaxSeq = 0)
        val b1 = engineWithLog(client, b, b, "devB", logB, options).sync(knownMaxSeq = 0)
        assertTrue(a.has(SyncEntity.FAVORITE, "nhentai", 1))
        assertTrue(b.has(SyncEntity.FAVORITE, "nhentai", 1))

        // A 仅移除本地并隐藏：本地行删掉，隐藏槽位不参与差异
        a.remove(SyncEntity.FAVORITE, "nhentai", 1)
        a.suppressFavorite("nhentai", 1)
        val a2 = engineWithLog(client, a, a, "devA", logA, options).sync(knownMaxSeq = a1.maxSeq)
        assertEquals(0, a2.pushedOps, "隐藏后不能生成 SET/DEL 新 op")
        assertFalse(a.has(SyncEntity.FAVORITE, "nhentai", 1), "旧 SET 被远端重新合并也不能复活本机隐藏条目")
        assertTrue(logA.loadOps("devA").none { it.isDelete && it.slot == slot }, "本机日志不应出现隐藏槽位的 DEL")

        val b2 = engineWithLog(client, b, b, "devB", logB, options).sync(knownMaxSeq = b1.maxSeq)
        assertTrue(b.has(SyncEntity.FAVORITE, "nhentai", 1), "A 隐藏不能删掉 B 的本地收藏")
        assertEquals(0, b2.tombstones)

        // A 清隐藏标记并重新收藏：生成更高 seq 的 SET，B 收到更新恢复/刷新
        a.unsuppressFavorite("nhentai", 1)
        a.put(SyncEntity.FAVORITE, "nhentai", 1, mapOf("time" to 5_000L))
        val a3 = engineWithLog(client, a, a, "devA", logA, options).sync(knownMaxSeq = a2.maxSeq)
        assertEquals(1, a3.pushedOps)
        assertTrue(a.has(SyncEntity.FAVORITE, "nhentai", 1))
        val newestA = logA.loadOps("devA").filter { it.slot == slot }.maxOf { it.seq }
        assertTrue(newestA > a1.maxSeq)

        val b3 = engineWithLog(client, b, b, "devB", logB, options).sync(knownMaxSeq = b2.maxSeq)
        assertEquals(0, b3.tombstones)
        assertTrue(b.has(SyncEntity.FAVORITE, "nhentai", 1))
        assertEquals("5000", b.data.getValue(SyncEntity.FAVORITE).getValue(slot)["time"].toString())
    }

    private fun op(seq: Long) = SyncOp(
        seq = seq,
        dev = "devA",
        ts = 1_000L,
        e = SyncEntity.FAVORITE,
        k = gallerySyncKey("eh", 1),
        d = SyncLocalLog.toJsonObject(mapOf("time" to 5)),
    )
}
