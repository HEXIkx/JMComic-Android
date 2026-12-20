package com.jmcomic.android.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class PageSlice<T>(val items: List<T>, val hasMore: Boolean = items.isNotEmpty())

/**
 * 简单分页加载器。页面从 1 开始，由各接口适配层换算成服务端页号。
 * 状态放在内存中，切换底部 Tab 时由 RootScreen 持有，避免重复请求。
 */
class PagedLoader<T>(
    private val loader: suspend (page: Int) -> PageSlice<T>,
) {
    val items = mutableStateListOf<T>()
    var page by mutableStateOf(0)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loadedOnce by mutableStateOf(false)
        private set

    private var generation = 0

    suspend fun refresh() {
        generation++
        val gen = generation
        // 新一轮刷新必须重置进行中标记，否则并发触发（如 LaunchedEffect(Unit)+LaunchedEffect(mode)）
        // 时旧一轮一直占着 isLoading，界面会永远停在加载中。
        isLoading = false
        page = 0
        items.clear()
        hasMore = true
        error = null
        loadedOnce = false
        loadNextInternal(gen)
    }

    suspend fun loadMore() {
        if (isLoading || !hasMore) return
        loadNextInternal(generation)
    }

    private suspend fun loadNextInternal(gen: Int) {
        if (isLoading) return
        isLoading = true
        error = null
        try {
            val next = page + 1
            val slice = loader(next)
            if (gen != generation) return
            items.addAll(slice.items)
            page = next
            hasMore = slice.hasMore
            loadedOnce = true
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (gen != generation) return
            error = t.userMessage()
        } finally {
            if (gen == generation) isLoading = false
        }
    }

    fun reset() {
        generation++
        page = 0
        items.clear()
        hasMore = true
        error = null
        loadedOnce = false
        isLoading = false
    }
}
