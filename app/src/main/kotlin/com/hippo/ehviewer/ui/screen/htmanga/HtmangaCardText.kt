package com.hippo.ehviewer.ui.screen.htmanga

/**
 * 绅士漫画卡片的第二行文案：页数/话数主文案 + 原有后缀（列表的 kind、全源结果的 language）。
 *
 * 主文案来自数据层 [com.hippo.ehviewer.htmanga.htmangaCardMeta]，未知时为 null；
 * 此时不要把 `0P` 画出来，只保留还有的后缀；两边都没有就返回 null（整行不显示）。
 */
internal fun htmangaCardText(meta: String?, suffix: String?): String? {
    val parts = listOfNotNull(
        meta?.takeIf { it.isNotBlank() },
        suffix?.takeIf { it.isNotBlank() },
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
