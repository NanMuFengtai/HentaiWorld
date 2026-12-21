package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.source.SourceGallery
import com.hippo.ehviewer.block.AutoBlockMatcher
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.nhentai.NhentaiApi

/*
 * 各原生发现列表的自动屏蔽字段提取：
 * 标题使用真实标题原文（区分大小写）；列表不返回标签的源明确传空列表，
 * 不为了标签规则额外请求详情。
 */

internal fun hitomiAutoBlockTitle(item: SourceGallery): String = item.title

internal fun hitomiAutoBlockTags(item: SourceGallery): List<String> = AutoBlockMatcher.tagStrings(item.tags)

internal fun htmangaAutoBlockTitle(item: SourceGallery): String = item.title

internal fun htmangaAutoBlockTags(@Suppress("UNUSED_PARAMETER") item: SourceGallery): List<String> = emptyList()

internal fun nhentaiAutoBlockTitle(item: NhentaiApi.GalleryItem): String = item.title

internal fun nhentaiAutoBlockTags(@Suppress("UNUSED_PARAMETER") item: NhentaiApi.GalleryItem): List<String> = emptyList()

internal fun jmAutoBlockTitle(item: JmApi.AlbumItem): String = item.name

internal fun jmAutoBlockTags(@Suppress("UNUSED_PARAMETER") item: JmApi.AlbumItem): List<String> = emptyList()

internal fun picacgAutoBlockTitle(item: SourceGallery): String = item.title

internal fun picacgAutoBlockTags(item: SourceGallery): List<String> = AutoBlockMatcher.tagStrings(item.tags)
