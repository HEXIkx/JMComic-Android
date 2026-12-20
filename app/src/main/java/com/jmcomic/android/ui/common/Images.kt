package com.jmcomic.android.ui.common

import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.net.JmConfigRepository
import com.jmcomic.android.core.net.JmImageUrls
import com.jmcomic.android.data.settings.AppSettings

/** 接口只返回相对图片路径，UI 渲染前统一补全图片域名。 */
fun Book.absoluteCover(settings: AppSettings, config: JmConfigRepository): Book =
    copy(coverUrl = JmImageUrls.cover(coverPath, settings, config))

fun List<Book>.absoluteCovers(settings: AppSettings, config: JmConfigRepository): List<Book> =
    map { it.absoluteCover(settings, config) }
