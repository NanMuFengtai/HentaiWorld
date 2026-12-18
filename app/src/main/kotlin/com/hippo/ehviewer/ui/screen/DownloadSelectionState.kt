package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.model.DownloadInfo

/** 多选键必须带站点：两个站同 gid 极常见，只用 gid 会一选串两本。 */
fun downloadSelectionKey(site: String, gid: Long): String = "$site:$gid"

val DownloadInfo.selectionKey: String get() = downloadSelectionKey(site, gid)

/**
 * 下载页的多选状态（纯数据，单测锁住）。
 *
 * 之前这个状态直接存成 `mutableStateMapOf<Long, DownloadInfo>`，选择逻辑散在
 * 列表项、顶栏、FAB 十来处 lambdas 里，结果就是**网格视图那条路根本没接线**：
 * 抽成不可变状态机之后，「进入选择态／全选／退出」只有一处实现，两套布局共用；
 * 选中项只存 `site:gid` 复合键，要 `DownloadInfo` 时从当前列表里取——过滤条件一变，
 * 就不会剩下一堆「已选 3 但只看得见 1 本」的幽灵选中。
 */
data class DownloadSelectionState(val selected: Set<String> = emptySet()) {

    /** 有选中项就是选择态：长按任意一张卡就进得去。 */
    val active: Boolean get() = selected.isNotEmpty()

    val count: Int get() = selected.size

    fun contains(key: String): Boolean = key in selected

    /** 长按/点击都要能进选择态，所以这个动作必须幂等。 */
    fun select(key: String): DownloadSelectionState = if (key in selected) this else copy(selected = selected + key)

    /** 选择态里再点同一张卡 = 取消它。 */
    fun toggle(key: String): DownloadSelectionState = if (key in selected) copy(selected = selected - key) else copy(selected = selected + key)

    /** 全选只选**当前列表里看得见的**，不是整个库。 */
    fun selectAll(keys: Collection<String>): DownloadSelectionState = copy(selected = keys.toSet())

    fun exit(): DownloadSelectionState = DownloadSelectionState()

    /**
     * 过滤条件变了之后调用：只保留还在列表里的选中项。
     *
     * 切到别的标签还留着选中项的话，批量删除会删掉用户看不见的书——这比多选进不去更危险。
     */
    fun retain(keys: Collection<String>): DownloadSelectionState {
        val visible = keys.toSet()
        val kept = selected intersect visible
        return if (kept.size == selected.size) this else copy(selected = kept)
    }
}
