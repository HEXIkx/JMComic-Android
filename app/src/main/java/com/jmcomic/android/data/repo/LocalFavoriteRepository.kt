package com.jmcomic.android.data.repo

import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.Folder
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmApiSpec
import com.jmcomic.android.core.parse.JmParser
import com.jmcomic.android.core.protocol.JmException
import com.jmcomic.android.data.db.FavoriteDao
import com.jmcomic.android.data.db.FavoriteEntity
import com.jmcomic.android.data.db.FavoriteFidEntity
import com.jmcomic.android.data.db.FavoriteFolderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * 本地收藏（桌面 favorite.db 的等价物）。与账号远端收藏互不影响；
 * 支持从远端导入、文件夹、批量移动/删除、更新章节数。
 */
class LocalFavoriteRepository(
    private val dao: FavoriteDao,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun observe(): Flow<List<Book>> = dao.observeAll().map { list -> list.map { it.toBook() } }

    suspend fun all(): List<Book> = dao.all().map { it.toBook() }

    suspend fun isFavorite(bookId: String): Boolean = dao.get(bookId) != null

    suspend fun add(book: Book) {
        dao.upsert(
            FavoriteEntity(
                bookId = book.id,
                title = book.title,
                author = book.authorText,
                coverUrl = book.coverPath,
                category = book.category,
                tagsJson = json.encodeToString(book.tags),
                description = book.description,
                tick = System.currentTimeMillis() / 1000,
                maxEpsNum = book.eps.size,
                lastUpTick = book.addTime,
            )
        )
    }

    suspend fun remove(bookId: String) {
        dao.delete(bookId)
    }

    suspend fun removeAll(bookIds: List<String>) {
        dao.deleteAll(bookIds)
        dao.deleteMappings(bookIds)
    }

    suspend fun folders(): List<Folder> = dao.folders().map { Folder(it.name, it.id.toString()) }

    suspend fun addFolder(name: String): Long =
        dao.insertFolder(FavoriteFolderEntity(name = name, tick = System.currentTimeMillis()))

    suspend fun deleteFolder(fid: Long) {
        dao.clearFolder(fid)
        dao.deleteFolder(fid)
    }

    suspend fun moveBooks(bookIds: List<String>, fid: Long) {
        dao.clearFolder(fid)
        bookIds.forEach { dao.insertMapping(FavoriteFidEntity(fid = fid, bookId = it)) }
    }

    suspend fun booksInFolder(fid: Long): Set<String> = dao.booksInFolder(fid).map { it.bookId }.toSet()

    suspend fun folderBookMap(): Map<Long, Set<String>> =
        dao.folderMappings().groupBy({ it.fid }, { it.bookId }).mapValues { it.value.toSet() }

    /** 从远端账号导入全部收藏（含文件夹），返回导入数量。 */
    suspend fun importFromRemote(
        remote: FavoriteRepository,
        onProgress: (String) -> Unit = {},
    ): Int = withContext(Dispatchers.IO) {
        val first = remote.page(1, "", "mr")
        val folderNames = first.folders.map { it.name }
        val localFolders = dao.folders()
        val nameToId = localFolders.associate { it.name to it.id }.toMutableMap()
        folderNames.forEach { name ->
            if (!nameToId.containsKey(name)) {
                nameToId[name] = dao.insertFolder(
                    FavoriteFolderEntity(name = name, tick = System.currentTimeMillis())
                )
            }
        }
        val tasks = mutableListOf("" to "")
        first.folders.forEach { tasks.add(it.name to it.fid) }
        var count = 0
        for ((name, fid) in tasks) {
            var page = 1
            var maxPage = 1
            while (page <= maxPage) {
                val data = remote.page(page, fid, "mr")
                if (data.count > 0) maxPage = (data.total - 1) / data.count + 1
                onProgress("$name $page/$maxPage")
                for (book in data.books) {
                    dao.upsert(book.toEntity())
                    count++
                    val localFid = nameToId[name]
                    if (localFid != null) {
                        dao.insertMapping(FavoriteFidEntity(fid = localFid, bookId = book.id))
                    }
                }
                page++
                if (page > 200) break
            }
        }
        count
    }

    /** 更新本地收藏的章节数/更新时间（逐本请求详情）。 */
    suspend fun refreshMeta(
        books: BookRepository,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        val list = dao.all()
        var done = 0
        for ((index, item) in list.withIndex()) {
            onProgress(index + 1, list.size)
            val detail = runCatching { books.detail(item.bookId) }.getOrNull() ?: continue
            dao.upsert(
                item.copy(
                    title = detail.book.title.ifBlank { item.title },
                    coverUrl = detail.book.coverPath,
                    maxEpsNum = detail.book.eps.size,
                    lastUpTick = detail.book.addTime,
                    tick = System.currentTimeMillis() / 1000,
                )
            )
            done++
        }
        done
    }

    private fun Book.toEntity(): FavoriteEntity = FavoriteEntity(
        bookId = id,
        title = title,
        author = authorText,
        coverUrl = coverPath,
        category = category,
        tagsJson = json.encodeToString(tags),
        description = description,
        tick = System.currentTimeMillis() / 1000,
        maxEpsNum = eps.size,
        lastUpTick = addTime,
    )

    private fun FavoriteEntity.toBook(): Book = Book(
        id = bookId,
        title = title,
        authors = author.split('&').filter { it.isNotBlank() },
        coverUrl = coverUrl,
        category = category,
        tags = runCatching {
            (json.parseToJsonElement(tagsJson) as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.content
            } ?: emptyList()
        }.getOrDefault(emptyList()),
        description = description,
        addTime = lastUpTick,
    )
}

/** 阅读历史（本地）。 */
class HistoryRepository(private val dao: com.jmcomic.android.data.db.HistoryDao) {

    fun observe(): Flow<List<com.jmcomic.android.data.db.HistoryEntity>> = dao.observeAll()

    suspend fun get(bookId: String): com.jmcomic.android.data.db.HistoryEntity? = dao.get(bookId)

    suspend fun addOrUpdate(
        bookId: String,
        name: String,
        epsId: Long,
        picIndex: Int,
        url: String,
        path: String,
    ) {
        dao.upsert(
            com.jmcomic.android.data.db.HistoryEntity(
                bookId = bookId,
                name = name,
                epsId = epsId,
                picIndex = picIndex,
                url = url,
                path = path,
                tick = System.currentTimeMillis() / 1000,
            )
        )
    }

    suspend fun delete(bookId: String) = dao.delete(bookId)

    suspend fun deleteAll(ids: List<String>) = dao.deleteAll(ids)

    suspend fun clear() = dao.clear()
}

/** 远端观看记录。 */
class RemoteHistoryRepository(
    private val api: JmApiClient,
) {
    suspend fun page(page: Int): com.jmcomic.android.core.model.SearchResult {
        val data = api.data(
            JmApiSpec(
                "/watch_list",
                mapOf("page" to page.toString(), "lang" to "CN"),
            )
        )
        return JmParser.parseHistory(data)
    }
}
