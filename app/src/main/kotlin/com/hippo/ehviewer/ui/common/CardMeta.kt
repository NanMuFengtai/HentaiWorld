package com.hippo.ehviewer.ui.common

/** 卡片封面的阅读状态角标/细进度条口径。 */
enum class CardReadState {
    None,
    Partial,
    Finished,
}

data class CardReadProgress(
    val state: CardReadState,
    /** 仅 [CardReadState.Partial] 有意义：已读页数 / 总页数。 */
    val fraction: Float,
)

/**
 * 阅读进度：读了一部分 → 细进度条；读到最后一页 → 读完角标；未读不画。
 *
 * `lastPageIndex` 是 0 起的当前页下标（Room progress/nhentai history 的 lastPage 口径），
 * 0 和「没读过」无法区分，沿用旧卡片的约定视为未读。
 */
fun cardReadProgress(lastPageIndex: Int, pages: Int): CardReadProgress {
    if (pages <= 0 || lastPageIndex <= 0) return CardReadProgress(CardReadState.None, 0f)
    if (lastPageIndex + 1 >= pages) return CardReadProgress(CardReadState.Finished, 1f)
    return CardReadProgress(CardReadState.Partial, ((lastPageIndex + 1).toFloat() / pages).coerceIn(0f, 1f))
}

/**
 * 页数/话数文案：未知页数整段隐藏；多话本只知话数只显示话数；
 * 同时有页数显示「N 话 · M 页」；单本显示「M 页」。单位由调用方本地化。
 */
fun pagesMetaText(pages: Int, chapters: Int?, pagesUnit: String, chaptersUnit: String): String? {
    val pagePart = pages.takeIf { it > 0 }?.let { "$it $pagesUnit" }
    val chapterPart = chapters?.takeIf { it > 0 }?.let { "$it $chaptersUnit" }
    return joinMeta(chapterPart, pagePart)
}

/** 拼卡片第二行：跳过 null/空白，不留孤立的「·」。 */
fun joinMeta(vararg parts: String?): String? = parts
    .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
    .takeIf { it.isNotEmpty() }
    ?.joinToString(" · ")

/** 作者为空或 (Disowned) 时不显示作者，也不留占位行。 */
fun visibleUploader(uploader: String?): String? = uploader
    ?.trim()
    ?.takeIf { it.isNotEmpty() && !it.equals("(Disowned)", ignoreCase = true) }

/** 无评分/0 分不画星级行。 */
fun hasVisibleRating(rating: Float): Boolean = rating > 0f

enum class CardStatusBadge {
    Downloaded,
    FinishedRead,
}

/** 封面状态角标，最多两个；已下载优先，其次读完。 */
fun cardStatusBadges(downloaded: Boolean, readState: CardReadState): List<CardStatusBadge> = buildList {
    if (downloaded) add(CardStatusBadge.Downloaded)
    if (readState == CardReadState.Finished) add(CardStatusBadge.FinishedRead)
}
