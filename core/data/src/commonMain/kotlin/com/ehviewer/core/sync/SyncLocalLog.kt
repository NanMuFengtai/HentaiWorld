package com.ehviewer.core.sync

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

interface SyncLogStore {
    suspend fun loadOps(deviceId: String): List<SyncOp>
    suspend fun saveOps(deviceId: String, ops: List<SyncOp>)
    suspend fun loadState(deviceId: String): Map<String, String>
    suspend fun saveState(deviceId: String, state: Map<String, String>)
}

/**
 * 用户主动删除的同步日志。
 *
 * 快照可能按窗口截断（HISTORY 只留最近 N 条），也可能因为读取失败/窗口缩小而少了条目，
 * **绝不能**拿「这次快照里没有」推断删除。只有这里明确记录的槽位才允许生成 DEL 墓碑。
 */
data class SyncDeleteRecord(
    val time: Long,
    /** 同槽位每次 record 都是新版本；commit/consume 必须匹配读取时的版本，旧回调无效。 */
    val revision: Long,
)

interface SyncDeleteSource {
    /**
     * 已确认完成的主动删除：槽位（`entity|site:gid`）→ 删除时间与版本。
     *
     * 只有数据库删除已经完成并标为 committed 的记录才能返回；还在 intent 阶段的记录不得生成 DEL。
     * 读取失败必须抛异常（中止本次同步），不能吞成空表。
     */
    suspend fun pendingDeletes(entity: String): Map<String, SyncDeleteRecord>

    /**
     * 删除已经写入本机同步日志并落盘后调用，确认消费。
     *
     * 只有在 DEL op 保存成功后才调用；消费失败可以重试，最坏多生成一条新 seq 的 DEL，
     * 但不能在删除未落日志前丢失记录。消费必须按读取时的 revision 匹配，不能误消费期间产生的新记录。
     */
    suspend fun consumeDeletes(entity: String, deletes: Map<String, SyncDeleteRecord>)
}

class InMemorySyncLogStore : SyncLogStore {
    private val ops = mutableMapOf<String, List<SyncOp>>()
    private val state = mutableMapOf<String, Map<String, String>>()
    override suspend fun loadOps(deviceId: String): List<SyncOp> = ops[deviceId].orEmpty()
    override suspend fun saveOps(deviceId: String, ops: List<SyncOp>) {
        this.ops[deviceId] = ops
    }
    override suspend fun loadState(deviceId: String): Map<String, String> = state[deviceId].orEmpty()
    override suspend fun saveState(deviceId: String, state: Map<String, String>) {
        this.state[deviceId] = state
    }
}

/**
 * 本机 op 日志 + 「上次同步时的本地状态」。
 *
 * 为什么不直接监听每个写库点、事后再记 op：改动点太散（收藏、历史、进度、下载、设置各自写），
 * 漏一处就永久不同步。这里改成**每次同步时比对当前库与上次快照**，
 * 任何路径改出来的数据都能被捡到，也不会重复推同样的内容。
 *
 * 纯内存实现：进程重启就重新全量比对（seq 从 knownMaxSeq 继续），正确性不受影响，只是会多推一轮。
 * 持久化留给 Android 侧（文件），这里只保证语义。
 */
class SyncLocalLog(private val store: SyncLogStore = InMemorySyncLogStore()) {
    private val pushed = mutableMapOf<String, MutableList<SyncOp>>()
    private val lastSynced = mutableMapOf<String, Map<String, String>>()

    /**
     * 把远端本机文件里的 op 并回本地日志（按 `(slot, seq, dev)` 去重）。
     *
     * 用于「远端比本地还多」的情形：本地文件被截断过（换机、文件系统出问题、PUT 被掐），
     * 直接按本地内容重推会把远端那些 op 覆盖掉。先把它们捡回来再推，两边就都完整了。
     *
     * @return 新增条数，0 表示远端没有本地缺的东西
     */
    suspend fun absorb(deviceId: String, ops: List<SyncOp>): Int {
        if (ops.isEmpty()) return 0
        val current = opsOf(deviceId)
        // 先把盘上「本进程没见过」的收进来：absorb 之后是整份覆盖写，
        // 不先对账的话，同步期间外部追加的 op 会被这一步抹掉。
        adoptExternalOps(deviceId, current)
        val known = current.mapTo(mutableSetOf()) { Triple(it.slot, it.seq, it.dev) }
        val added = ops.filter { Triple(it.slot, it.seq, it.dev) !in known }
        if (added.isNotEmpty()) {
            current += added
            current.sortWith(SyncOpOrder)
            store.saveOps(deviceId, current)
        }
        return added.size
    }

    suspend fun allOps(deviceId: String): List<SyncOp> = opsOf(deviceId)

    private suspend fun opsOf(deviceId: String): MutableList<SyncOp> {
        pushed[deviceId]?.let { return it }
        val loaded = store.loadOps(deviceId).toMutableList()
        pushed[deviceId] = loaded
        return loaded
    }

    /**
     * 写盘前与磁盘对账：把盘上已经有、本进程内存里没有的 op 并进来。
     *
     * 为什么要这一步：一次同步要几十秒（2.4MB 的日志来回搬），这期间另一个进程——
     * 脚本、另一份 App 实例、以后的后台 worker——可能往同一个 `<deviceId>.ops.jsonl`
     * 追加过 op。而 `saveOps` 是整份覆盖：不对账，那些 op 会在下一次落盘时**静默消失**，
     * 远端那份反而成了「正确」的旧版本。2026-12-07 并发一致性那轮就是这么复现的。
     *
     * 去重键和 [SyncMerge] 一致：`(slot, seq, dev)`。合并只并、不删（压实不走这里）。
     *
     * @return 并进来几条；0 表示盘上和内存一致
     */
    private suspend fun adoptExternalOps(deviceId: String, ops: MutableList<SyncOp>): Int {
        val known = ops.mapTo(mutableSetOf()) { Triple(it.slot, it.seq, it.dev) }
        val extra = store.loadOps(deviceId).filter { Triple(it.slot, it.seq, it.dev) !in known }
        if (extra.isEmpty()) return 0
        ops += extra
        ops.sortWith(SyncOpOrder)
        return extra.size
    }

    private suspend fun stateOf(deviceId: String): Map<String, String> {
        lastSynced[deviceId]?.let { return it }
        val loaded = store.loadState(deviceId)
        lastSynced[deviceId] = loaded
        return loaded
    }

    suspend fun collectLocalChanges(
        source: SyncSource,
        options: SyncOptions,
        deviceId: String,
        knownMaxSeq: Long,
        now: Long,
    ): List<SyncOp> {
        val ops = opsOf(deviceId)
        // 必须在对账之后再算 seq：外部追加的 op 可能 seq 更大，
        // 先算的话新 op 会拿到一个更小的 seq，在合并里被外部那条压住。
        adoptExternalOps(deviceId, ops)
        var seq = maxOf(knownMaxSeq, ops.maxOfOrNull { it.seq } ?: 0L) + 1
        val previous = stateOf(deviceId)
        val current = LinkedHashMap<String, String>()
        val historyTimes = HashMap<String, Long>()
        val newOps = ArrayList<SyncOp>()
        val ackDeletes = LinkedHashMap<String, MutableMap<String, SyncDeleteRecord>>()
        val deleteSource = source as? SyncDeleteSource
        // 先读已确认删除，再采集当前快照：已 committed 的删除意味着数据库删除已经成功完成，
        // 之后快照里若还有该条目只能是删除后的重新写入/回写，而不是拍在删除之前的旧快照。
        // 这样并发删除最多推迟一轮生成 DEL，不会因为快照过期把 DEL 误判成「重新存在」而吞掉。
        val pendingByEntity = LinkedHashMap<String, Map<String, SyncDeleteRecord>>()
        if (deleteSource != null) {
            options.entities.forEach { entity ->
                pendingByEntity[entity] = deleteSource.pendingDeletes(entity)
            }
        }
        // 本机有意排除的槽位（如隐藏收藏）：不参与 SET/DEL 差异生成与状态记录。
        val suppressedByEntity = LinkedHashMap<String, Set<String>>()
        options.entities.forEach { entity ->
            suppressedByEntity[entity] = source.suppressedSlots(entity)
        }

        options.entities.forEach { entity ->
            val suppressed = suppressedByEntity[entity].orEmpty()
            source.snapshot(entity).forEach { (slot, payload) ->
                if (slot in suppressed) return@forEach
                val canonical = canonicalPayload(payload)
                current[slot] = canonical
                if (entity == SyncEntity.HISTORY) {
                    payloadTime(payload)?.let { historyTimes[slot] = it }
                }
                if (previous[slot] != canonical) {
                    newOps += SyncOp(
                        seq = seq++,
                        dev = deviceId,
                        ts = now,
                        e = entity,
                        k = slot.substringAfter('|'),
                        op = SyncOpType.SET,
                        d = toJsonObject(payload),
                    )
                }
            }
        }

        // 上次有、这次没有 → 本机删了，写墓碑。
        // HISTORY 例外：快照会按 historyLimit 截断，窗口变化/缩限并不等于用户删除；
        // 历史删除只从 [SyncDeleteSource.pendingDeletes] 的显式记录生成墓碑。
        previous.keys.filter { it !in current }.forEach { slot ->
            val entity = slot.substringBefore('|')
            if (entity !in options.entities) return@forEach
            if (entity == SyncEntity.HISTORY) return@forEach
            if (slot in suppressedByEntity[entity].orEmpty()) return@forEach
            newOps += SyncOp(
                seq = seq++,
                dev = deviceId,
                ts = now,
                e = entity,
                k = slot.substringAfter('|'),
                op = SyncOpType.DEL,
                d = null,
            )
        }

        if (deleteSource != null) {
            options.entities.forEach { entity ->
                val pending = pendingByEntity[entity].orEmpty()
                if (pending.isNotEmpty()) {
                    val acked = LinkedHashMap<String, SyncDeleteRecord>()
                    pending.forEach { (slot, delete) ->
                        if (!slot.startsWith("$entity|")) return@forEach
                        if (slot in suppressedByEntity[entity].orEmpty()) return@forEach
                        acked[slot] = delete
                        // 已确认的删除在快照之前已完成（pending 先于快照读取）。快照里还有记录时，
                        // 只有条目时间晚于删除时间才视为删除后重新加入；时间不晚于删除时间
                        // （远端回写旧值/同毫秒/时钟回拨）仍生成 DEL，由同步保护在本地确为新写入时补 SET。
                        if (entity == SyncEntity.HISTORY) {
                            val currentTime = historyTimes[slot]
                            if (currentTime != null && currentTime > delete.time) return@forEach
                        } else if (slot in current) {
                            return@forEach
                        }
                        newOps += SyncOp(
                            seq = seq++,
                            dev = deviceId,
                            // 显式删除的墓碑时间用真实删除时间；同步期间重新加入的判断和墓碑清理都以它为准。
                            ts = delete.time,
                            e = entity,
                            k = slot.substringAfter('|'),
                            op = SyncOpType.DEL,
                            d = null,
                        )
                    }
                    if (acked.isNotEmpty()) ackDeletes[entity] = acked
                }
            }
        }

        ops += newOps
        if (newOps.isNotEmpty()) store.saveOps(deviceId, ops)
        lastSynced[deviceId] = current
        store.saveState(deviceId, current)
        // op 已落本机日志后才消费显式删除；失败保留记录，下一轮重补 DEL 也不会漏删
        ackDeletes.forEach { (entity, deletes) -> deleteSource?.consumeDeletes(entity, deletes) }
        return newOps
    }

    /**
     * 合并结果落库之后调用：把**库里实际的状态**记成快照。
     *
     * 不能拿合并结果里的 live 拼。线上 JSON 会丢掉 null 字段（`toJsonObject` 跳过 null），
     * 而库里快照还带着 `titleJpn=null` 这种键，两边 canonical 永远不相等，于是每一轮
     * 同步都把同一批记录重推一遍：seq 一路涨，冲突刚处理完就被新 seq 顶掉，收口永远不中。
     * 2026-12-06 在设备上抓到「每轮固定推 53 条、同一本 seq 1372→1425→1479」就是这个。
     */
    suspend fun remember(
        deviceId: String,
        source: SyncSource,
        options: SyncOptions,
        merged: MergeResult? = null,
    ) {
        val state = LinkedHashMap<String, String>()
        val suppressedByEntity = LinkedHashMap<String, Set<String>>()
        options.entities.forEach { entity ->
            suppressedByEntity[entity] = source.suppressedSlots(entity)
        }
        options.entities.forEach { entity ->
            val suppressed = suppressedByEntity[entity].orEmpty()
            source.snapshot(entity).forEach { (slot, payload) ->
                if (slot in suppressed) return@forEach
                val canonical = canonicalPayload(payload)
                // 本轮合并结果没有覆盖到的 HISTORY 行（例如同步期间重新加入、或被墓碑保护跳过删除）
                // 不能记成「已同步」，否则下一轮 collectLocalChanges 会认为没变化而永久不推 SET。
                // 故意从上次快照里省略，让下一轮按正常差异补推。
                // 但 winner 是已超过保留期的 expired tombstone（本轮不应用）时保持既有语义：
                // 本地行仍记入上次状态，不能因补推 SET 把远端已过期的删除重新复活。
                if (entity == SyncEntity.HISTORY && merged != null) {
                    val live = merged.live[slot]
                    val expired = merged.expiredTombstones.containsKey(slot)
                    if (!expired && (live == null || canonicalPayload(live.d) != canonical)) return@forEach
                }
                state[slot] = canonical
            }
        }
        lastSynced[deviceId] = state
        store.saveState(deviceId, state)
    }

    companion object {
        private fun payloadTime(payload: Map<String, Any?>?): Long? = when (val value = payload?.get("time")) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull()
            else -> null
        }

        /**
         * 只比内容，不比格式：键排序后拼起来，用来判断「这条真的变了没」。
         *
         * null 值两边都跳过：JSON 侧本来就不带 null 键，map 侧要是留着就永远对不上。
         */
        fun canonicalPayload(payload: Map<String, Any?>?): String {
            if (payload == null) return ""
            return payload.entries
                .filter { it.value != null }
                .sortedBy { it.key }
                .joinToString("&") { "${it.key}=${it.value}" }
        }

        fun canonicalPayload(json: JsonObject?): String {
            if (json == null) return ""
            return json.entries
                .filter { it.value !is JsonNull }
                .sortedBy { it.key }
                .joinToString("&") { "${it.key}=${it.value}" }
        }

        fun toJsonObject(payload: Map<String, Any?>): JsonObject {
            val content = LinkedHashMap<String, JsonPrimitive>()
            payload.forEach { (key, value) ->
                when (value) {
                    null -> Unit
                    is String -> content[key] = JsonPrimitive(value)
                    is Int -> content[key] = JsonPrimitive(value)
                    is Long -> content[key] = JsonPrimitive(value)
                    is Boolean -> content[key] = JsonPrimitive(value)
                    is Float -> content[key] = JsonPrimitive(value)
                    is Double -> content[key] = JsonPrimitive(value)
                    else -> content[key] = JsonPrimitive(value.toString())
                }
            }
            return JsonObject(content)
        }
    }
}
