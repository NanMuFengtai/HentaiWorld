package com.hippo.ehviewer.ui.theme

import androidx.compose.runtime.mutableIntStateOf

/**
 * 阅读器系统栏接管的纯逻辑状态机（可 JVM 单测）。
 *
 * - 第一个进入的阅读器保存「进入前外观」；之后重叠进入的阅读器不会覆盖这份原值。
 * - 所有阅读器组成栈，最后进入的是当前所有者。任意阅读器退出后：
 *   - 栈非空：应用当前栈顶（最新进入且仍在场）的外观；
 *   - 栈为空：恢复第一次保存的进入前原值，并通知根组合按全局主题重写。
 * - 每次进入/退出递增版本；根组合订阅 [isActive]，阅读器内层效果订阅 [ownershipVersion]，
 *   这样旧阅读器退出后，新的所有者会重新应用自己的外观与可见性。
 */
open class ReaderSystemBarsOverrideState {
    /** 状态栏/导航栏是否使用浅色底上的深色图标。 */
    data class Appearance(
        val lightStatusBars: Boolean,
        val lightNavigationBars: Boolean,
    )

    sealed interface Result {
        data class Apply(val appearance: Appearance) : Result

        data class Restore(val appearance: Appearance) : Result

        data object None : Result
    }

    private data class Owner(
        val token: Any,
        var appearance: Appearance,
    )

    private val owners = mutableListOf<Owner>()
    private var originalAppearance: Appearance? = null
    private val version = mutableIntStateOf(0)

    /** 供阅读器内层效果作为 key/监听：任何进入或退出都会变化。 */
    val ownershipVersion: Int get() = version.intValue

    /** 根组合读它来订阅接管状态；没有阅读器接管时返回 false。 */
    val isActive: Boolean
        get() {
            version.intValue
            return owners.isNotEmpty()
        }

    val activeCount: Int get() = owners.size

    val currentAppearance: Appearance? get() = owners.lastOrNull()?.appearance

    fun isOwner(token: Any): Boolean = owners.lastOrNull()?.token === token

    fun enter(token: Any, appearance: Appearance, current: Appearance): Result {
        val existing = owners.firstOrNull { it.token === token }
        if (existing != null) {
            existing.appearance = appearance
            return if (owners.last() === existing) Result.Apply(appearance) else Result.None
        }
        if (owners.isEmpty()) originalAppearance = current
        owners.add(Owner(token, appearance))
        version.intValue += 1
        return Result.Apply(appearance)
    }

    fun update(token: Any, appearance: Appearance): Result {
        val owner = owners.firstOrNull { it.token === token } ?: return Result.None
        owner.appearance = appearance
        return if (owners.last() === owner) Result.Apply(appearance) else Result.None
    }

    fun exit(token: Any): Result {
        val index = owners.indexOfFirst { it.token === token }
        if (index < 0) return Result.None
        owners.removeAt(index)
        version.intValue += 1
        if (owners.isEmpty()) {
            val saved = originalAppearance
            originalAppearance = null
            return saved?.let(Result::Restore) ?: Result.None
        }
        return Result.Apply(owners.last().appearance)
    }
}
