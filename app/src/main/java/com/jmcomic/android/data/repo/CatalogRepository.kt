package com.jmcomic.android.data.repo

import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.CategoryPage
import com.jmcomic.android.core.model.HomeBlock
import com.jmcomic.android.core.model.SearchFilter
import com.jmcomic.android.core.model.SearchResult
import com.jmcomic.android.core.model.WeekCategory
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmApiSpec
import com.jmcomic.android.core.parse.JmParser
import com.jmcomic.android.core.protocol.apiLang
import com.jmcomic.android.data.settings.SettingsRepository

/** 首页/搜索/分类/排行/每周必看。 */
class CatalogRepository(
    private val api: JmApiClient,
    private val settings: SettingsRepository,
) {
    private fun lang(): String = settings.current().apiLang()

    suspend fun promote(): List<HomeBlock> {
        val data = api.data(
            JmApiSpec("/promote", mapOf("page" to "0", "lang" to lang()))
        )
        return JmParser.parseHomeBlocks(data)
    }

    suspend fun latest(page: Int): List<Book> {
        val data = api.data(
            JmApiSpec("/latest", mapOf("page" to page.toString(), "lang" to lang()))
        )
        return JmParser.parseLatest(data)
    }

    suspend fun serialization(day: Int, type: String, page: Int): SearchResult {
        val params = mutableMapOf(
            "type" to type,
            "date" to day.toString(),
            "page" to page.toString(),
            "lang" to lang(),
        )
        val data = api.data(JmApiSpec("/serialization", params))
        return JmParser.parseSerialization(data)
    }

    suspend fun categories(): CategoryPage {
        val data = api.data(JmApiSpec("/categories", mapOf("lang" to lang())))
        return JmParser.parseCategories(data)
    }

    suspend fun categoryFilter(
        category: String,
        sort: String,
        page: Int,
        time: String = "a",
    ): SearchResult {
        val order = if (time == "a" || time.isBlank()) sort else "${sort}_$time"
        val params = mutableMapOf(
            "lang" to lang(),
            "order" to "",
            "o" to order,
        )
        if (page > 1) params["page"] = page.toString()
        if (category.isNotBlank()) params["c"] = category
        val data = api.data(JmApiSpec("/categories/filter", params))
        return JmParser.parseSearch(data)
    }

    suspend fun search(filter: SearchFilter): SearchResult {
        val params = mutableMapOf(
            "search_query" to filter.keyword,
            "lang" to lang(),
        )
        if (filter.page >= 1) params["page"] = filter.page.toString()
        if (filter.sort.isNotBlank()) params["o"] = filter.sort
        filter.searchType?.takeIf { it.isNotBlank() }?.let { params["search_type"] = it }
        filter.year?.takeIf { it.isNotBlank() }?.let { params["y"] = it }
        filter.month?.takeIf { it.isNotBlank() }?.let { params["m"] = it }
        val data = api.data(JmApiSpec("/search", params))
        return JmParser.parseSearch(data)
    }

    suspend fun randomRecommend(): List<Book> {
        val data = api.data(JmApiSpec("/random_recommend", mapOf("lang" to lang())))
        return JmParser.parseBookList(data)
    }

    suspend fun hotTags(): List<String> {
        val data = api.data(JmApiSpec("/hot_tags", mapOf("lang" to lang())))
        return JmParser.parseHotTags(data)
    }

    suspend fun weekCategories(page: Int = 0): List<WeekCategory> {
        val data = api.data(
            JmApiSpec("/week", mapOf("lang" to lang(), "page" to page.toString()))
        )
        return JmParser.parseWeekCategories(data)
    }

    suspend fun weekFilter(id: String, type: String, page: Int = 0): List<Book> {
        val params = mutableMapOf(
            "page" to page.toString(),
            "id" to id,
            "type" to type,
            "lang" to lang(),
        )
        val data = api.data(JmApiSpec("/week/filter?", params))
        return JmParser.parseBookList(
            (data as? kotlinx.serialization.json.JsonObject)?.get("list") ?: data
        )
    }
}
