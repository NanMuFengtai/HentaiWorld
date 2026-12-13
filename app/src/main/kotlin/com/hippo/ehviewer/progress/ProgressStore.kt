package com.hippo.ehviewer.progress

import com.hippo.ehviewer.util.AppLog
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TAG = "ProgressStore"

/**
 * 鍏釜婧愬叡鐢ㄧ殑闃呰杩涘害琛細`site:id -> 鐪嬪埌绗嚑椤礰銆? *
 * 涓轰粈涔堣鏈夛細鍏釜婧愮殑杩涘害浠ュ墠鍚勫瓨鍚勭殑鈥斺€擡 绔欏啓 Room 鐨?progress 琛ㄣ€乶hentai 鍐欒嚜宸辩殑
 * history.json銆佺婕暱鍘嗗彶鏂囦欢銆乭itomi/缁呭＋婕敾鍙湪鍐呭瓨鎴栧崐閫旓紝鑰岀敤鎴凤紙鐮栧 12-13锛? * 鐐瑰嚭鐨勭‖鎸囨爣鏄€屽紓甯搁€€鍑洪噸鏂版墦寮€锛岄槄璇昏繘搴︿笉涓㈠け銆嶃€傞偅灏辫鏈変竴涓墍鏈夋簮閮藉啓銆? * 鎵€鏈夐〉闈㈤兘鑳借鐨勫湴鏂广€? *
 * 璁捐鍙栬垗锛? * - 鍗曟枃浠?JSON锛坄files/progress.json`锛夛紝涓嶅紩 Room锛氳繖閲屽瓨鐨勬槸銆屾渶杩戠湅鍒扮殑椤点€嶏紝
 *   涓嶉渶瑕佷簨鍔★紱涓€鏈竴鏉★紝浣撻噺寰堝皬銆? * - **id 鏄瓧绗︿覆**锛氬摂鍜旂殑鏈瓙 id 鏄?24 浣嶅崄鍏繘鍒躲€乭itomi 鏄暟瀛椾覆锛屼箣鍓嶇敤 Long
 *   瑁呬笉涓嬶紝瀵艰嚧杩欎袱涓簮鍘嬫牴娌″啓杩涚粺涓€琛紙璐ㄦ 12-13 鏌ュ嚭鏉ョ殑锛夈€? * - **澶氳瘽鏈繛銆屽摢涓€璇濄€嶄竴璧疯**锛圼Entry.chapter]锛夛細绂佹极/鍝斿挃涓€璇濅竴鏉★紝璇︽儏椤电画璇? *   鎵嶇煡閬撳洖鍝竴璇濓紝鑰屼笉鏄彧鍥炵鍑犻〉銆? * - 鍐呭瓨閲屽厛鏇存柊銆?*绔嬪埢**寮傛钀界洏锛? 寤惰繜 + dirty 鍚堝苟锛夛細浠ュ墠鏄?500ms 闃叉姈锛? *   缈婚〉鍚庡己閫€灏变涪涓€椤碉紙璐ㄦ瀹炴祴 419ms 杩樻槸鏃у€硷級銆傜幇鍦ㄧ獥鍙ｇ缉鍒颁竴娆″啓鐩橈紙鍑犳绉掞級锛? *   寮洪€€鍩烘湰鏉ヤ笉鍙婂崱杩涘幓銆? * - **鎵€鏈夎鍐欓兘璧板悓涓€鎶婇攣**锛氳皟鐢ㄦ柟鏄槄璇诲櫒鍜岃鎯呴〉锛宻uspend + 鍗忕▼鎺掗槦鍙嶈€屼細璁? *   銆岀炕椤靛啓杩涘害銆嶅拰銆岄€€鍑烘椂 flush銆嶄簰鐩告彃闃熴€備絾搴忓垪鍖栦笌鍐欑洏绉诲埌閿佸锛岄伩鍏嶅啓鏂囦欢鏃? *   鍗′綇涓荤嚎绋嬬殑缈婚〉鍥炶皟銆? * - 鑰佺殑鍥涘鏈哄埗缁х画淇濈暀锛堜笉涓㈢敤鎴峰凡鏈夎繘搴︼級锛岃繖閲屾槸鍙犲姞鍐欏叆銆佺粺涓€璇诲彇銆? */
object ProgressStore {

    @Serializable
    data class Entry(
        val page: Int,
        /** 鎬婚〉鏁帮細鐭ラ亾鏃跺啓涓婏紝鐢ㄦ潵鍒ゆ柇銆岃瀹屼簡銆嶃€?*/
        val total: Int = 0,
        /** 澶氳瘽鏈殑銆屽摢涓€璇濄€嶏紙绂佹极 chapterId / 鍝斿挃 chapterId锛夛紱鍗曡瘽鏈负 null銆?*/
        val chapter: String? = null,
        val updatedAt: Long = 0L,
    )

    @Serializable
    private data class Snapshot(
        val version: Int = 1,
        val entries: Map<String, Entry> = emptyMap(),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }
    private val lock = Any()
    private val io = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "progress-store") }

    private var file: File? = null
    private var loaded = false
    private val entries = HashMap<String, Entry>()
    private var pendingFlush: ScheduledFuture<*>? = null

    /** 鍐呭瓨閲屾湁杩樻病钀藉埌纾佺洏鐨勬敼鍔ㄣ€傚啓鐩樻湡闂村張缈婚〉鏃堕潬瀹冨喅瀹氳涓嶈鍐嶅啓涓€娆°€?*/
    private var dirty = false

    /** UI 订阅用：每次内存里的进度变了就 +1，详情页据此重读 [entryOf]。 */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private fun keyOf(site: String, id: String) = "$site:$id"

    /** 缁戝畾鏂囦欢锛汚pp 鍚姩鏃惰皟鐢ㄤ竴娆★紝娴嬭瘯閲屾寚鍒颁复鏃舵枃浠躲€?*/
    fun bind(file: File) {
        synchronized(lock) {
            this.file = file
            loaded = false
            entries.clear()
            dirty = false
        }
    }

    /** 璇讳竴鏈殑杩涘害锛涙病鏈夎褰曡繑鍥?null銆?*/
    fun pageOf(site: String, id: String): Int? = synchronized(lock) {
        ensureLoadedLocked()
        entries[keyOf(site, id)]?.page
    }

    /** 璇︽儏椤佃銆岃鍒?x/y銆嶅拰銆屼笂娆℃槸鍝竴璇濄€嶏紝涓€璧风粰銆?*/
    fun entryOf(site: String, id: String): Entry? = synchronized(lock) {
        ensureLoadedLocked()
        entries[keyOf(site, id)]
    }

    /**
     * 璁颁竴椤点€傜炕椤典細杩炵画瑙﹀彂锛屾墍浠ュ彧鍔ㄥ唴瀛?+ 绔嬪埢鎺掍竴娆″紓姝ヨ惤鐩橈紙鍐欑洏鏈熼棿鐨勬柊鏀瑰姩浼氬悎骞讹級銆?     *
     * 鍚屼竴鏈線鍥炵炕涔熷啓锛氶€€鍑哄幓鍐嶈繘鏉ュ簲璇ュ洖鍒版渶鍚庡仠鐣欑殑浣嶇疆锛岃€屼笉鏄渶杩滆鍒扮殑鍦版柟銆?     */
    fun set(site: String, id: String, page: Int, total: Int = 0, chapter: String? = null) {
        if (id.isBlank() || page < 0) return
        synchronized(lock) {
            ensureLoadedLocked()
            val key = keyOf(site, id)
            val old = entries[key]
            if (old != null && old.page == page && (total <= 0 || old.total == total) && old.chapter == chapter) return
            entries[key] = Entry(
                page = page,
                total = total.takeIf { it > 0 } ?: old?.total ?: 0,
                chapter = chapter ?: old?.chapter,
                updatedAt = System.currentTimeMillis(),
            )
        }
        _version.value += 1
        scheduleFlush()
    }

    /** 绔嬪埢钀界洏锛堥€€鍑洪槄璇诲櫒銆佽繘鍚庡彴鏃剁敤锛夛細鎶婂綋鍓嶅唴瀛樼姸鎬佸悓姝ュ啓鍒扮鐩樸€?*/
    fun flush() {
        val snapshot = synchronized(lock) {
            pendingFlush?.cancel(false)
            pendingFlush = null
            dirty = false
            Snapshot(entries = HashMap(entries))
        }
        writeSnapshot(snapshot)
    }

    /**
     * 鎺掍竴娆″紓姝ヨ惤鐩樸€?     *
     * 寤惰繜 0锛氬己閫€涓㈤〉鐨勭獥鍙ｅ氨鏄繖鍑犲崄姣鍒板嚑姣锛岃秺鐭秺濂姐€傚啓鐩樻湡闂村張缈讳簡椤碉紝
     * drain 浼氭妸 `dirty` 鍐嶅啓涓€杞紝鎵€浠ヤ笉浼氭紡銆?     */
    private fun scheduleFlush() {
        synchronized(lock) {
            dirty = true
            if (pendingFlush != null) return
            pendingFlush = io.schedule({ drain() }, FLUSH_DELAY_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun drain() {
        while (true) {
            val snapshot = synchronized(lock) {
                dirty = false
                Snapshot(entries = HashMap(entries))
            }
            writeSnapshot(snapshot)
            val more = synchronized(lock) {
                if (dirty) {
                    true
                } else {
                    pendingFlush = null
                    false
                }
            }
            if (!more) return
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val target = file ?: return
        if (!target.exists()) return
        runCatching {
            val snapshot = json.decodeFromString<Snapshot>(target.readText())
            entries.putAll(snapshot.entries)
            AppLog.i(TAG, "loaded ${entries.size} entries from ${target.name}")
        }.onFailure { AppLog.w(TAG, "read failed, start empty", it) }
    }

    private fun writeSnapshot(snapshot: Snapshot) {
        val target = file ?: return
        runCatching {
            target.parentFile?.mkdirs()
            val text = json.encodeToString(snapshot)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(target)) {
                target.writeText(text)
                tmp.delete()
            }
        }.onFailure { AppLog.w(TAG, "write failed", it) }
    }

    /** 娴嬭瘯鐢細娓呯┖鍐呭瓨涓庣鐩橈紝鍒妸涓婁竴涓敤渚嬬殑鏁版嵁甯﹁繘鏉ャ€?*/
    internal fun resetForTest() {
        synchronized(lock) {
            pendingFlush?.cancel(false)
            pendingFlush = null
            loaded = false
            entries.clear()
            dirty = false
            file?.delete()
        }
    }

    /** 钀界洏璋冨害寤惰繜锛堟绉掞級銆? = 缈诲畬绔嬪埢鍐欙紝寮洪€€绐楀彛鍙墿涓€娆″啓鐩樼殑鏃堕棿銆?*/
    private const val FLUSH_DELAY_MS = 0L
}
