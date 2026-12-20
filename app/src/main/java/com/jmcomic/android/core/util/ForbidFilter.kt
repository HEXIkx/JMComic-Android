package com.jmcomic.android.core.util

import com.jmcomic.android.core.model.Book
import com.jmcomic.android.data.settings.AppSettings

/** 屏蔽词过滤：按分类/标签/标题命中即隐藏（对应桌面端隐藏功能）。 */
fun Book.isForbidden(settings: AppSettings): Boolean {
    val words = settings.ForbidWords.filter { it.isNotBlank() }
    if (words.isEmpty()) return false
    fun hit(text: String) = words.any { text.contains(it, ignoreCase = true) }
    if (settings.IsForbidTitle != 0 && hit(title)) return true
    if (settings.IsForbidTag != 0 && tags.any { hit(it) }) return true
    if (settings.IsForbidCategory != 0 && (hit(category) || hit(subCategory))) return true
    return false
}

fun List<Book>.forbidFiltered(settings: AppSettings): List<Book> =
    if (settings.ForbidWords.isEmpty()) this else filterNot { it.isForbidden(settings) }
