package com.ehviewer.core.sync

/**
 * 本机数据的读取侧：把当前库里的状态变成一组 op。
 *
 * 抽成接口是为了引擎本身不依赖 Room——这样合并、推送、冲突统计都能在纯 JVM 测试里跑。
 */
interface SyncSource {
    /** 当前库里该同步的全部记录，key 是 [SyncOp.slot]，value 是载荷。 */
    suspend fun snapshot(entity: String): Map<String, Map<String, Any?>>

    /**
     * 本地有意排除、不参与同步比较的槽位（`entity|site:gid`）。
     *
     * 这些槽位既不能生成 SET，也不能因为从上次快照里消失而生成 DEL（例如仅在本机隐藏的收藏）。
     * 只影响本机差异生成与 [SyncLocalLog.remember] 的状态记录；默认没有排除项。
     */
    suspend fun suppressedSlots(entity: String): Set<String> = emptySet()
}

/** 应用侧：把合并结果写回库。 */
interface SyncSink {
    suspend fun apply(entity: String, live: Map<String, SyncOp>, tombstones: Map<String, SyncOp>)
}

data class SyncOptions(
    /** 要同步的实体；按拍板默认：收藏/画廊/进度/历史开，下载与设置关 */
    val entities: List<String> = listOf(
        SyncEntity.GALLERY,
        SyncEntity.FAVORITE,
        SyncEntity.PROGRESS,
        SyncEntity.HISTORY,
    ),
    /** 历史只留最近 N 条，避免越同步越大 */
    val historyLimit: Int = 500,
    /** 远端根目录 */
    val remoteRoot: String = "ehviewer-pro",
    /** 上传后读回校验（防服务端静默截断） */
    val verifyUpload: Boolean = true,
    /**
     * 没有本地变更也把本机日志整体推一次。
     *
     * 给「外部往本机日志追加过 op」的场景用（冲突处理时写的那条）。不推的话，那条 op
     * 只活在本地：下一次合并看不到它，赢家还是旧的那条，冲突会立刻重现。
     * WebDAV 没有 append，只能整份 PUT，所以代价和普通推送一样。
     */
    val forcePushOwnLog: Boolean = false,
)

data class SyncReport(
    val pushedOps: Int,
    val pulledOps: Int,
    val appliedRecords: Int,
    val tombstones: Int,
    val conflicts: List<SyncConflict>,
    val corruptLines: Int,
    val devices: Int,
    val maxSeq: Long,
    /** 这次同步顺手补传了本机日志（远端文件缺失或为空）——首装/服务端被清空时会出现 */
    val restoredOwnLog: Boolean = false,
) {
    val ok: Boolean get() = pushedOps >= 0
}

/**
 * 一次同步 = 推本机日志 + 拉所有设备日志 + 合并 + 落库。
 *
 * 远端布局（每个设备一个文件，只由自己写，避免 WebDAV 没有 CAS 导致的互相覆盖）：
 * ```
 * <remoteRoot>/devices/<deviceId>/ops.jsonl
 * ```
 * 一行一条 [SyncOp]。追加写，读的时候整份读回来（op 量级是千条，几十 KB 的事）。
 */
class SyncEngine(
    private val client: WebDavClient,
    private val source: SyncSource,
    private val sink: SyncSink,
    private val deviceId: String,
    private val options: SyncOptions = SyncOptions(),
    private val now: () -> Long = { 0 },
    private val localLog: SyncLocalLog = SyncLocalLog(),
) {
    /**
     * @param knownMaxSeq 本机目前见过最大的 seq（上一次同步的 [SyncReport.maxSeq]）
     */
    suspend fun sync(knownMaxSeq: Long): SyncReport {
        val root = options.remoteRoot.trim('/')
        client.ensureCollection("$root/devices")

        // 1. 本机变更 → 新 op
        val localOps = localLog.collectLocalChanges(source, options, deviceId, knownMaxSeq, now())
        val ownPath = "$root/devices/$deviceId/ops.jsonl"
        var ownOps = localLog.allOps(deviceId)
        var localBytes = SyncCodec.encodeAll(ownOps).encodeToByteArray()
        // 只有明确 404（客户端契约：stat 返回 null）才代表远端没有本机文件；
        // 超时/401/403/5xx/解析失败必须在写之前抛出去，绝不能当成「不存在」覆盖远端。
        val remoteOwn = client.stat(ownPath)
        val remoteSize = remoteOwn?.contentLength

        // 远端本机日志存在且可能和本地不同、或者本地这次要写（新 op/强制推/大小未知）时，
        // 先读回远端并严格校验。只有确认本地日志是远端的超集（缺的 op 已全部 absorb）后，
        // 才允许整份 PUT；读不回、解析损坏、大小不一致都中止，不拿本地覆盖远端。
        var repaired = 0
        var remoteBytes: ByteArray? = null
        val needCheckRemote = remoteOwn != null && (
            localOps.isNotEmpty() ||
                options.forcePushOwnLog ||
                remoteSize == null ||
                remoteSize != localBytes.size.toLong()
            )
        if (needCheckRemote) {
            val fetched = client.get(ownPath)
            if (remoteSize != null && fetched.size.toLong() != remoteSize) {
                throw DavException(
                    DavException.Kind.PROTOCOL,
                    null,
                    "远端日志大小与 PROPFIND 不一致（声明 ${remoteSize}B、实际 ${fetched.size}B）：已中止写入",
                    detail = DavException.Detail.REMOTE_LOG_SIZE_MISMATCH,
                )
            }
            val decoded = SyncCodec.decodeAll(fetched.decodeToString())
            if (decoded.corruptLines > 0) {
                throw DavException(
                    DavException.Kind.PROTOCOL,
                    null,
                    "远端日志有 ${decoded.corruptLines} 行无法解析：已中止写入，保留远端与本地数据",
                    detail = DavException.Detail.REMOTE_LOG_CORRUPT,
                )
            }
            val localKeys = ownOps.mapTo(HashSet()) { Triple(it.slot, it.seq, it.dev) }
            val missing = decoded.ops.filter { Triple(it.slot, it.seq, it.dev) !in localKeys }
            if (missing.isNotEmpty()) {
                repaired = localLog.absorb(deviceId, decoded.ops)
                if (repaired > 0) {
                    ownOps = localLog.allOps(deviceId)
                    localBytes = SyncCodec.encodeAll(ownOps).encodeToByteArray()
                }
            }
            remoteBytes = fetched
        }

        // 远端不存在（明确 404）或已确认本地是远端超集且内容不同 → 整份上传。
        // 远端存在但这次不需要读（本地无变更且大小一致）时绝不写。
        val remoteMissing = remoteOwn == null
        val remoteDiffers = remoteBytes != null && !remoteBytes.contentEquals(localBytes)
        val pushOwn = remoteMissing ||
            remoteDiffers ||
            repaired > 0 ||
            localOps.isNotEmpty() ||
            options.forcePushOwnLog
        // 推必须在拉之前：冲突处理追加的那条 op 要先落到远端，这次合并才看得见它把赢家换掉
        if (pushOwn) {
            if (remoteMissing) client.ensureCollection("$root/devices/$deviceId")
            client.put(path = ownPath, bytes = localBytes, verify = options.verifyUpload)
        }

        // 2. 拉所有设备的日志
        //    PROPFIND depth=1 会把请求的集合本身也列进来（Nextcloud/群晖都这样），
        //    要把它剔掉，否则 devices 计数会多 1、还会去读 devices/ops.jsonl 这种不存在的路径。
        val selfPath = "/$root/devices"
        val selfDir = "$root/devices/$deviceId"
        val deviceDirs = client.list("$root/devices", depth = 1)
            .filter { it.isCollection && it.path.trimEnd('/') != selfPath.trimEnd('/') }
        // 自己的那份用本地内存里的 ownOps：刚 PUT 上去的就是它，再从远端 GET 回来是纯浪费
        // （实测一轮同步多下 30 KB ~ 450 KB，等于把刚传的又原样拉一遍）。
        // 合并必须**包含**自己的 op 才能得到全局一致的结果，但那份数据本地就有。
        //
        // 注意 `deviceDirs` 不删自己那一项：`devices` 计数要算上本机，只跳过读文件。
        val remoteOps = ArrayList<SyncOp>(ownOps)
        var corrupt = 0
        deviceDirs.forEach { dir ->
            if (dir.path.trim('/') == selfDir) return@forEach
            val path = "${dir.path}/ops.jsonl"
            val text = runCatching { client.get(path).decodeToString() }.getOrElse {
                if (it is DavException && it.kind == DavException.Kind.NOT_FOUND) return@forEach
                throw it
            }
            val decoded = SyncCodec.decodeAll(text)
            corrupt += decoded.corruptLines
            remoteOps += decoded.ops
        }

        // 3. 合并（本机日志也在里面，所以结果是全局一致的）
        val merged = SyncMerge.merge(remoteOps, now())
        // 网络阶段可能用户已重新加入本地 HISTORY：应用墓碑前先看最新本地行。
        // 本地行时间不早于墓碑时间（同毫秒或更晚，按删除后重新加入处理）就跳过删除；
        // 老历史（时间更早）仍按墓碑正常清理。
        val hasHistoryTombstones = SyncEntity.HISTORY in options.entities &&
            merged.tombstones.keys.any { it.startsWith("${SyncEntity.HISTORY}|") }
        val freshHistory = if (hasHistoryTombstones) source.snapshot(SyncEntity.HISTORY) else emptyMap()
        options.entities.forEach { entity ->
            val live = merged.live.filterKeys { it.startsWith("$entity|") }.mapKeys { it.key }
            var tomb = merged.tombstones.filterKeys { it.startsWith("$entity|") }
            if (entity == SyncEntity.HISTORY && tomb.isNotEmpty()) {
                tomb = tomb.filterValues { op ->
                    val local = freshHistory[op.slot]
                    if (local == null) return@filterValues true
                    val localTime = payloadTime(local)
                    !(localTime != null && localTime >= op.ts)
                }
            }
            if (live.isNotEmpty() || tomb.isNotEmpty()) {
                sink.apply(entity, live, tomb)
            }
        }

        // 4. 记下这次落库之后库里的真实状态，下次只推真正变过的
        // merged 传入后，本轮合并未覆盖到的本地 HISTORY 行不会记成已同步，下一轮会自动补 SET。
        localLog.remember(deviceId, source, options, merged)

        return SyncReport(
            pushedOps = localOps.size,
            pulledOps = remoteOps.size,
            appliedRecords = merged.live.size,
            tombstones = merged.tombstones.size,
            conflicts = merged.conflicts,
            corruptLines = corrupt,
            devices = deviceDirs.size,
            maxSeq = maxOf(merged.maxSeq, knownMaxSeq),
            // 远端缺失/半份/被本机捡回来补推，且这次没有新 op：就是一次「补传」
            restoredOwnLog = (remoteMissing || remoteDiffers || repaired > 0) && localOps.isEmpty(),
        )
    }

    private fun payloadTime(payload: Map<String, Any?>?): Long? = when (val value = payload?.get("time")) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }
}
