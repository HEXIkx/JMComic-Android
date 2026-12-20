package com.jmcomic.android.data.repo

import android.content.Context
import android.net.Uri
import com.jmcomic.android.data.db.JmDatabase
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 配置备份：设置 + 本地记录（收藏/历史/下载清单/本地库/NAS/搜索历史）打包为 zip。
 * 不含漫画文件本身；密码字段为 Keystore 加密值，换设备后无法解密，会在导入时重置。
 */
class BackupRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    private val db: JmDatabase,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

    data class RestoreResult(val success: Boolean, val message: String)

    suspend fun export(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dao = db.downloadDao()
            val tasks = dao.tasks()
            val eps = tasks.flatMap { dao.epsList(it.bookId) }
            val favoriteDao = db.favoriteDao()
            val history = db.historyDao()
            val local = db.localDao()
            val nas = db.nasDao()
            val search = db.searchHistoryDao()
            val entries = mapOf(
                "settings.json" to settings.exportJson(),
                "download_tasks.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.DownloadTaskEntity.serializer()), tasks),
                "download_eps.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.DownloadEpsEntity.serializer()), eps),
                "favorites.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.FavoriteEntity.serializer()), favoriteDao.all()),
                "favorite_folders.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.FavoriteFolderEntity.serializer()), favoriteDao.folders()),
                "favorite_fids.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.FavoriteFidEntity.serializer()), favoriteDao.folderMappings()),
                "history.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.HistoryEntity.serializer()), history.all()),
                "local_books.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.LocalBookEntity.serializer()), local.all()),
                "local_categories.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.LocalCategoryEntity.serializer()), local.categories()),
                "nas_profiles.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.NasProfileEntity.serializer()), nas.profiles()),
                "nas_uploads.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.NasUploadEntity.serializer()), nas.uploads()),
                "search_history.json" to json.encodeToString(ListSerializer(com.jmcomic.android.data.db.SearchHistoryEntity.serializer()), search.all()),
                "meta.json" to """{"app":"JMComic-Android","version":"1.3.8-android.1","time":${System.currentTimeMillis()}}""",
            )
            val output = context.contentResolver.openOutputStream(uri) ?: return@runCatching false
            ZipOutputStream(BufferedOutputStream(output)).use { zip ->
                entries.forEach { (name, content) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
            true
        }.getOrDefault(false)
    }

    suspend fun import(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        runCatching {
            val map = mutableMapOf<String, String>()
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (entry.isDirectory) continue
                        map[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                    }
                }
            } ?: return@runCatching RestoreResult(false, "无法读取备份文件")
            val settingsJson = map["settings.json"] ?: return@runCatching RestoreResult(false, "备份缺少 settings.json")
            if (!settings.importJson(settingsJson)) return@runCatching RestoreResult(false, "设置解析失败")

            db.clearAllTables()
            decodeList(map, "download_tasks.json", com.jmcomic.android.data.db.DownloadTaskEntity.serializer())
                .forEach { db.downloadDao().upsertTask(it) }
            decodeList(map, "download_eps.json", com.jmcomic.android.data.db.DownloadEpsEntity.serializer())
                .forEach { db.downloadDao().upsertEps(it) }
            decodeList(map, "favorites.json", com.jmcomic.android.data.db.FavoriteEntity.serializer())
                .forEach { db.favoriteDao().upsert(it) }
            decodeList(map, "favorite_folders.json", com.jmcomic.android.data.db.FavoriteFolderEntity.serializer())
                .forEach { db.favoriteDao().insertFolder(it) }
            decodeList(map, "favorite_fids.json", com.jmcomic.android.data.db.FavoriteFidEntity.serializer())
                .forEach { db.favoriteDao().insertMapping(it) }
            decodeList(map, "history.json", com.jmcomic.android.data.db.HistoryEntity.serializer())
                .forEach { db.historyDao().upsert(it) }
            decodeList(map, "local_books.json", com.jmcomic.android.data.db.LocalBookEntity.serializer())
                .forEach { db.localDao().upsert(it) }
            decodeList(map, "local_categories.json", com.jmcomic.android.data.db.LocalCategoryEntity.serializer())
                .forEach { db.localDao().addCategory(it) }
            decodeList(map, "nas_profiles.json", com.jmcomic.android.data.db.NasProfileEntity.serializer())
                .forEach { db.nasDao().upsertProfile(it) }
            decodeList(map, "nas_uploads.json", com.jmcomic.android.data.db.NasUploadEntity.serializer())
                .forEach { db.nasDao().insertUpload(it) }
            decodeList(map, "search_history.json", com.jmcomic.android.data.db.SearchHistoryEntity.serializer())
                .forEach { db.searchHistoryDao().insert(it) }
            RestoreResult(true, "导入完成，请重启应用以完全生效")
        }.getOrElse { RestoreResult(false, it.message ?: "导入失败") }
    }

    fun defaultFileName(): String {
        val day = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault()).format(Date())
        return "jmcomic-backup-$day.zip"
    }

    private fun <T> decodeList(
        map: Map<String, String>,
        name: String,
        serializer: kotlinx.serialization.KSerializer<T>,
    ): List<T> {
        val text = map[name] ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(serializer), text)
        }.getOrDefault(emptyList())
    }
}
