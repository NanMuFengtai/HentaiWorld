package com.hippo.ehviewer.ui.screen.detail

/**
 * 详情页 canonical 作品链接（只用于复制/分享，不跟用户自定镜像域名走）。
 *
 * 格式按 `docs/design/DETAIL-CAPABILITIES-1219.md`：
 * - nhentai / 禁漫为新增纯函数（上线前真机确认）；
 * - hitomi / 绅士漫画沿用 iOS 导出器已有格式；
 * - 哔咔没有可靠作品网页模板，不在这里构造。
 */
object DetailLinks {
    fun nhentaiGalleryUrl(id: Long): String = "https://nhentai.net/g/$id/"

    fun hitomiGalleryUrl(id: String): String = "https://hitomi.la/galleries/$id.html"

    fun htmangaGalleryUrl(id: String): String = "https://www.wnacg.com/photos-index-aid-$id.html"
}

/** 长编号（如哔咔 24 位十六进制）在编号行只显示前 6 + … + 后 4；复制仍用完整 id。 */
fun abbreviateDetailId(id: String): String = if (id.length > 12) "${id.take(6)}…${id.takeLast(4)}" else id
