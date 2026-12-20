package com.jmcomic.android.ui.book

import com.jmcomic.android.core.model.Book

/**
 * 漫画详情页内存缓存：从详情页进入阅读器/评论/标签搜索再返回时直接复用，
 * 避免重新请求；只有用户手动返回（系统返回或标题栏返回）时才清除。
 * 超过 30 条按 LRU 淘汰，防止长时间浏览撑大内存。
 */
object BookDetailCache {

    data class Entry(
        val book: Book,
        val isFavorite: Boolean,
        val lastReadEps: Int?,
        val lastReadPage: Int,
        val scrollIndex: Int = 0,
        val scrollOffset: Int = 0,
    )

    private val map = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean =
            size > 30
    }

    @Synchronized
    fun get(bookId: String): Entry? = map[bookId]

    @Synchronized
    fun put(bookId: String, entry: Entry) {
        map[bookId] = entry
    }

    @Synchronized
    fun remove(bookId: String) {
        map.remove(bookId)
    }

    @Synchronized
    fun saveScroll(bookId: String, index: Int, offset: Int) {
        val old = map[bookId] ?: return
        map[bookId] = old.copy(scrollIndex = index, scrollOffset = offset)
    }
}
