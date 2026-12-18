package com.hippo.ehviewer.ui.tools

import com.ehviewer.core.model.BaseGalleryInfo
import com.hippo.ehviewer.progress.ProgressStore
import com.hippo.ehviewer.ui.reader.ReaderScreenArgs

/** 数字 id：优先 gidText 里的十进制（部分源的完整性 id 存在文本），否则退回 gid。 */
internal fun numericGalleryId(info: BaseGalleryInfo): Long = info.gidText?.toLongOrNull() ?: info.gid

/**
 * 哔咔入口参数。ProgressStore 进度键是 `(SiteKey.PICACG, 完整 24 位 id)`，
 * Entry.chapter 是 chapterId 字符串；无记录时沿用旧行为的第 1 话第 1 页。
 * page < 0 表示按记录续读，明确页号则只覆盖页、章节仍优先用记录。
 */
internal fun picacgReaderArgs(
    id: String,
    page: Int,
    entry: ProgressStore.Entry?,
): ReaderScreenArgs.Picacg {
    val chapter = entry?.chapter?.takeIf { it.isNotBlank() } ?: "1"
    val targetPage = if (page < 0) entry?.page?.coerceAtLeast(0) ?: 0 else page
    return ReaderScreenArgs.Picacg(id, chapter = chapter, page = targetPage)
}

/** nhentai 入口参数；进度键是 `(SiteKey.NHENTAI, 数字 id 的字符串)`，无 chapter。 */
internal fun nhentaiReaderArgs(
    id: Long,
    page: Int,
    entry: ProgressStore.Entry?,
): ReaderScreenArgs.Nhentai {
    val targetPage = if (page < 0) entry?.page?.coerceAtLeast(0) ?: 0 else page
    return ReaderScreenArgs.Nhentai(id, page = targetPage)
}

/**
 * 禁漫入口参数。进度键是 `(SiteKey.JM, albumId 的字符串)`，chapter 存 chapterId 的十进制字符串；
 * 无记录/记录无章时用 albumId 当默认章（单话本的章节 id 就是 albumId），从第 1 页起。
 */
internal fun jmReaderArgs(
    albumId: Long,
    page: Int,
    entry: ProgressStore.Entry?,
): ReaderScreenArgs.Jm {
    val chapterId = entry?.chapter?.toLongOrNull() ?: albumId
    val targetPage = if (page < 0) entry?.page?.coerceAtLeast(0) ?: 0 else page
    return ReaderScreenArgs.Jm(albumId, chapterId = chapterId, page = targetPage)
}
