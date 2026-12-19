package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.source.SourceGallery

/**
 * 列表分页合并：按作品 id 去重并保留首次出现的位置。
 *
 * offset 分页遇到站点新增投稿时，上一页末尾的条目可能再次出现在下一页开头；
 * 未去重会让列表（Lazy 网格 key = id）冲突。reset 时 incoming 自身也要去重。
 */
internal fun mergeSourceGalleryPage(
    current: List<SourceGallery>,
    incoming: List<SourceGallery>,
    reset: Boolean,
): List<SourceGallery> = (if (reset) incoming else current + incoming).distinctBy { it.id }
