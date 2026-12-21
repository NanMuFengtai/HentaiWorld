package com.hippo.ehviewer.block

import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private const val AUTO_BLOCK_TAG = "AutoBlock"
private val autoBlockJson = Json { ignoreUnknownKeys = true }

/**
 * 规范化：trim 关键字 → 丢弃空白/两个勾选都关闭的规则 → 按精确 keyword（区分大小写）去重，
 * 重复项 flags 取 OR，保持首次出现顺序。
 */
internal fun normalizeAutoBlockRules(rules: List<AutoBlockRule>): List<AutoBlockRule> {
    val merged = LinkedHashMap<String, AutoBlockRule>()
    for (rule in rules) {
        val keyword = rule.keyword.trim()
        if (keyword.isEmpty() || (!rule.matchTitle && !rule.matchTag)) continue
        val existing = merged[keyword]
        merged[keyword] = if (existing == null) {
            rule.copy(keyword = keyword)
        } else {
            existing.copy(
                matchTitle = existing.matchTitle || rule.matchTitle,
                matchTag = existing.matchTag || rule.matchTag,
            )
        }
    }
    return merged.values.toList()
}

internal fun encodeAutoBlockRules(rules: List<AutoBlockRule>): String = autoBlockJson.encodeToString(ListSerializer(AutoBlockRule.serializer()), normalizeAutoBlockRules(rules))

/** 空白内容视为空规则；JSON 损坏/非法返回 null（由调用方按空规则回落并记警告）。 */
internal fun decodeAutoBlockRules(raw: String?): List<AutoBlockRule>? {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        normalizeAutoBlockRules(
            autoBlockJson.decodeFromString(ListSerializer(AutoBlockRule.serializer()), raw),
        )
    } catch (_: Exception) {
        null
    }
}

/**
 * 自动屏蔽规则存储（复用 Settings 的 DataStore 字符串键 `auto_block_rules`）。
 *
 * - [snapshot] 同步读取已落盘规则，列表首次加载前也能拿到已存规则；
 * - [rules] 供 UI 监听，首次值也来自已存规则；
 * - [replaceRules] 串行化并发写并用 DataStore 原子事务提交，空规则存回默认 null。
 */
object AutoBlockStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    @Volatile
    private var lastMalformedRaw: String? = null

    private val _rules = MutableStateFlow(loadFromStore())
    val rules: StateFlow<List<AutoBlockRule>> = _rules.asStateFlow()

    init {
        scope.launch {
            Settings.autoBlockRules.valueFlow().collect { raw ->
                _rules.value = parseStoreRules(raw)
            }
        }
    }

    fun snapshot(): List<AutoBlockRule> = loadFromStore()

    suspend fun replaceRules(rules: List<AutoBlockRule>) {
        val normalized = normalizeAutoBlockRules(rules)
        writeMutex.withLock {
            val encoded = if (normalized.isEmpty()) null else encodeAutoBlockRules(normalized)
            Settings.withMutableSnapshot { it[Settings.autoBlockRules] = encoded }
            _rules.value = normalized
        }
    }

    private fun loadFromStore(): List<AutoBlockRule> = parseStoreRules(Settings.autoBlockRules.value)

    private fun parseStoreRules(raw: String?): List<AutoBlockRule> {
        val decoded = decodeAutoBlockRules(raw)
        if (decoded != null) {
            lastMalformedRaw = null
            return decoded
        }
        if (lastMalformedRaw != raw) {
            lastMalformedRaw = raw
            // 不记录原始内容（关键字属于用户输入），只记一条可定位的警告。
            AppLog.w(AUTO_BLOCK_TAG, "自动屏蔽规则存储内容损坏，已按空规则处理")
        }
        return emptyList()
    }
}
