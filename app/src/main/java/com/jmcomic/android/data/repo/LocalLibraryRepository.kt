package com.jmcomic.android.data.repo

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.jmcomic.android.data.db.LocalBookEntity
import com.jmcomic.android.data.db.LocalDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "jxl", "apng")

/** 本地漫画扫描/读取。规则对齐桌面端 task_local.py 的目录、ZIP、CBZ 导入。 */
class LocalLibraryRepository(
    private val context: Context,
    private val dao: LocalDao,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val zipCacheDir = File(context.cacheDir, "local_zips").apply { mkdirs() }
    private val coverDir = File(context.cacheDir, "local_covers").apply { mkdirs() }

    fun observe(): Flow<List<LocalBookEntity>> = dao.observeAll()

    suspend fun all(): List<LocalBookEntity> = dao.all()

    suspend fun get(id: String): LocalBookEntity? = dao.get(id)

    suspend fun epsOf(mainId: String): List<LocalBookEntity> = dao.epsOf(mainId)

    suspend fun categories(): List<Pair<String, Set<String>>> {
        val rows = dao.categories()
        return rows.groupBy({ it.category }, { it.bookId }).map { it.key to it.value.toSet() }
    }

    suspend fun addCategory(category: String, bookId: String) {
        dao.addCategory(com.jmcomic.android.data.db.LocalCategoryEntity(category, bookId))
    }

    suspend fun deleteCategory(category: String) = dao.deleteCategory(category)

    suspend fun deleteBooks(ids: List<String>) {
        dao.deleteAll(ids)
        ids.forEach { dao.deleteBookCategory(it) }
    }

    suspend fun updateProgress(id: String, index: Int) {
        dao.updateProgress(id, index, System.currentTimeMillis())
    }

    // ------------------------------------------------------------------
    // 导入
    // ------------------------------------------------------------------

    /** 导入单本目录：沿子目录下沉，找到第一个含图片的目录。 */
    suspend fun importSingleFolder(uri: Uri): Int = withContext(Dispatchers.IO) {
        val tree = DocumentFile.fromTreeUri(context, uri) ?: return@withContext 0
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val parsed = parseDeep(tree, uri.toString(), "") ?: return@withContext 0
        insert(parsed)
        1
    }

    /** 导入单个 zip/cbz。 */
    suspend fun importZip(uri: Uri): Int = withContext(Dispatchers.IO) {
        val parsed = parseZip(uri) ?: return@withContext 0
        insert(parsed)
        1
    }

    /** 批量导入：把所选树上每个子目录/压缩包当作一本书（目录内部仍按章节展开）。 */
    suspend fun importBatch(uri: Uri): Int = withContext(Dispatchers.IO) {
        val tree = DocumentFile.fromTreeUri(context, uri) ?: return@withContext 0
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        var count = 0
        tree.listFiles().forEach { child ->
            when {
                child.isDirectory -> {
                    val parsed = scanRecursive(child, uri.toString(), child.name.orEmpty())
                    if (parsed != null) {
                        insert(parsed)
                        count++
                    }
                }
                child.isFile && isZip(child.name.orEmpty()) -> {
                    val parsed = parseZip(child.uri)
                    if (parsed != null) {
                        insert(parsed)
                        count++
                    }
                }
            }
        }
        count
    }

    private data class ParsedPage(val name: String)

    private data class ParsedBook(
        val title: String,
        val fileUri: String,
        val relativePath: String,
        val isZip: Boolean,
        val pages: List<ParsedPage>,
        val children: List<ParsedBook> = emptyList(),
    ) {
        val id: String
            get() = md5("$fileUri|$relativePath|$title|${pages.size}|${children.size}")
    }

    private suspend fun insert(parsed: ParsedBook) {
        if (parsed.children.isNotEmpty()) {
            val parent = parsed.toEntity(isParent = true)
            dao.upsert(parent)
            parsed.children.forEach { child ->
                dao.upsert(child.toEntity(parentId = parent.id))
            }
        } else {
            val entity = parsed.toEntity()
            dao.upsert(entity)
            if (parsed.pages.isNotEmpty()) {
                val cover = extractCover(entity.id)
                if (cover.isNotBlank()) dao.upsert(entity.copy(cover = cover))
            }
        }
    }

    private fun ParsedBook.toEntity(parentId: String = "", isParent: Boolean = false): LocalBookEntity {
        return LocalBookEntity(
            id = id,
            title = title.ifBlank { "未命名" },
            file = fileUri,
            path = relativePath,
            cover = "",
            epsId = 0,
            isZipFile = isZip,
            lastIndex = 0,
            lastEpsId = 0,
            addTime = System.currentTimeMillis(),
            lastReadTime = 0,
            picCnt = if (isParent) 0 else pages.size,
            picJson = if (isParent) "[]" else json.encodeToString(pages.map { it.name }),
            mainId = if (isParent) id else parentId.ifBlank { id },
        )
    }

    private fun parseDeep(doc: DocumentFile, fileUri: String, startPath: String): ParsedBook? {
        var current = doc
        var path = startPath
        var guard = 0
        while (guard++ < 20) {
            val files = current.listFiles()
            val images = files.filter { it.isFile && isImageName(it.name.orEmpty()) }
            if (images.isNotEmpty()) {
                val names = sortNatural(images.mapNotNull { it.name })
                return ParsedBook(
                    title = current.name ?: doc.name ?: "未命名",
                    fileUri = fileUri,
                    relativePath = path,
                    isZip = false,
                    pages = names.map { ParsedPage(it) },
                )
            }
            val nextDir = files.firstOrNull { it.isDirectory } ?: return null
            path = if (path.isBlank()) nextDir.name.orEmpty() else "$path/${nextDir.name}"
            current = nextDir
        }
        return null
    }

    private fun scanRecursive(doc: DocumentFile, fileUri: String, title: String): ParsedBook? {
        val files = doc.listFiles()
        val images = files.filter { it.isFile && isImageName(it.name.orEmpty()) }
        if (images.isNotEmpty()) {
            val names = sortNatural(images.mapNotNull { it.name })
            val subPath = doc.name.orEmpty()
            return ParsedBook(
                title = title.ifBlank { doc.name ?: "未命名" },
                fileUri = fileUri,
                relativePath = if (subPath.isBlank()) "" else subPath,
                isZip = false,
                pages = names.map { ParsedPage(it) },
            )
        }
        val children = mutableListOf<ParsedBook>()
        files.forEach { child ->
            when {
                child.isDirectory -> {
                    val sub = scanRecursive(child, fileUri, child.name.orEmpty())
                    if (sub != null) children.add(sub)
                }
                child.isFile && isZip(child.name.orEmpty()) -> {
                    val zip = parseZip(child.uri)
                    if (zip != null) children.add(zip)
                }
            }
        }
        if (children.isEmpty()) return null
        if (children.size == 1) return children.first()
        return ParsedBook(
            title = title.ifBlank { doc.name ?: "未命名" },
            fileUri = fileUri,
            relativePath = doc.name.orEmpty(),
            isZip = false,
            pages = emptyList(),
            children = children,
        )
    }

    private fun parseZip(uri: Uri): ParsedBook? {
        val zipFile = cachedZip(uri) ?: return null
        return runCatching {
            ZipFile(zipFile).use { zip ->
                val entries = zip.entries().asSequence().filter { !it.isDirectory }.toList()
                val images = entries.filter { isImageName(it.name) }
                if (images.isEmpty()) return@runCatching null
                // 选择图片最多的目录（与桌面端规则一致）
                val byDir = images.groupBy { it.name.substringBeforeLast('/', "") }
                val best = byDir.maxByOrNull { it.value.size } ?: return@runCatching null
                val names = sortNatural(best.value.map { it.name.substringAfterLast('/') })
                ParsedBook(
                    title = displayName(uri)?.substringBeforeLast('.') ?: "未命名",
                    fileUri = uri.toString(),
                    relativePath = best.key,
                    isZip = true,
                    pages = names.map { ParsedPage(it) },
                )
            }
        }.getOrNull()
    }

    private fun cachedZip(uri: Uri): File? {
        val target = File(zipCacheDir, md5(uri.toString()) + ".zip")
        if (target.isFile && target.length() > 0) return target
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.takeIf { it.isFile }
        }.getOrNull()
    }

    private suspend fun extractCover(bookId: String): String {
        return runCatching {
            val bytes = readPageBytes(bookId, 0) ?: return ""
            val target = File(coverDir, "$bookId.img")
            target.writeBytes(bytes)
            target.absolutePath
        }.getOrDefault("")
    }

    // ------------------------------------------------------------------
    // 读取
    // ------------------------------------------------------------------

    suspend fun localPages(bookId: String): List<String> = withContext(Dispatchers.IO) {
        val entity = dao.get(bookId) ?: return@withContext emptyList()
        runCatching { json.decodeFromString<List<String>>(entity.picJson) }.getOrDefault(emptyList())
    }

    suspend fun readPageBytes(bookId: String, index: Int): ByteArray? = withContext(Dispatchers.IO) {
        val entity = dao.get(bookId) ?: return@withContext null
        readRawPage(entity, index)
    }

    private fun readRawPage(entity: LocalBookEntity, index: Int): ByteArray? {
        val names = runCatching { json.decodeFromString<List<String>>(entity.picJson) }.getOrDefault(emptyList())
        val name = names.getOrNull(index) ?: return null
        return if (entity.isZipFile) {
            val zip = cachedZip(Uri.parse(entity.file)) ?: return null
            runCatching {
                ZipFile(zip).use { zf ->
                    val entryName = if (entity.path.isBlank()) name else "${entity.path}/$name"
                    zf.getEntry(entryName)?.let { entry -> zf.getInputStream(entry)?.use { it.readBytes() } }
                }
            }.getOrNull()
        } else {
            runCatching {
                val tree = DocumentFile.fromTreeUri(context, Uri.parse(entity.file)) ?: return null
                var dir = tree
                if (entity.path.isNotBlank()) {
                    for (part in entity.path.split('/')) {
                        dir = dir.findFile(part) ?: return null
                    }
                }
                val file = dir.findFile(name) ?: return null
                context.contentResolver.openInputStream(file.uri)?.use { it.readBytes() }
            }.getOrNull()
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private fun isImageName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

    private fun isZip(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in setOf("zip", "cbz")

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null, null, null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    private fun sortNatural(names: List<String>): List<String> = names.sortedWith(
        Comparator { a, b -> naturalCompare(a, b) }
    )

    private fun naturalCompare(a: String, b: String): Int {
        val regex = Regex("(\\d+)")
        val pa = regex.split(a)
        val pb = regex.split(b)
        val na = regex.findAll(a).map { it.value.toLongOrNull() ?: 0L }.toList()
        val nb = regex.findAll(b).map { it.value.toLongOrNull() ?: 0L }.toList()
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val sa = pa.getOrElse(i) { "" }
            val sb = pb.getOrElse(i) { "" }
            val cmp = sa.compareTo(sb, ignoreCase = true)
            if (cmp != 0) return cmp
            if (i < na.size && i < nb.size) {
                val cmpn = na[i].compareTo(nb[i])
                if (cmpn != 0) return cmpn
            }
        }
        return a.compareTo(b)
    }

}

private fun md5(text: String): String {
    val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }
}
