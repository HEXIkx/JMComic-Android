package com.jmcomic.android.data.repo

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.jmcomic.android.core.image.ImageFormats
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.storage.KeystoreSecret
import com.jmcomic.android.core.storage.StorageGateway
import com.jmcomic.android.data.db.DownloadDao
import com.jmcomic.android.data.db.NasDao
import com.jmcomic.android.data.db.NasProfileEntity
import com.jmcomic.android.data.db.NasUploadEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 网络存储：WebDAV / SMB / SMBv3 / 本地目录。
 * 上传内容为“已下载章节打包的 zip/cbz”，cbz 额外写 ComicInfo.xml。
 */
class NasRepository(
    private val context: Context,
    private val dao: NasDao,
    private val downloadDao: DownloadDao,
    private val keystore: KeystoreSecret,
    private val storage: StorageGateway,
    private val downloads: DownloadManager,
    private val bookRepository: BookRepository,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val zipDir = File(context.cacheDir, "nas_zip").apply { mkdirs() }

    fun observeProfiles(): Flow<List<NasProfileEntity>> = dao.observeProfiles()

    fun observeUploads(): Flow<List<NasUploadEntity>> = dao.observeUploads()

    suspend fun profiles(): List<NasProfileEntity> = dao.profiles()

    suspend fun profile(id: Long): NasProfileEntity? = dao.profile(id)

    suspend fun saveProfile(
        id: Long,
        name: String,
        protocol: Int,
        host: String,
        port: Int,
        user: String,
        passwordPlain: String?,
        path: String,
        optionsJson: String,
    ): Long {
        val existing = if (id > 0) dao.profile(id) else null
        val passwordEnc = when {
            passwordPlain == null -> existing?.passwordEnc.orEmpty()
            else -> keystore.encrypt(passwordPlain).orEmpty()
        }
        return dao.upsertProfile(
            NasProfileEntity(
                id = id,
                name = name,
                protocol = protocol,
                host = host,
                port = port,
                user = user,
                passwordEnc = passwordEnc,
                path = path,
                optionsJson = optionsJson,
                tick = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteProfile(id: Long) = dao.deleteProfile(id)

    fun passwordOf(profile: NasProfileEntity): String =
        keystore.decrypt(profile.passwordEnc).orEmpty()

    suspend fun testConnection(profile: NasProfileEntity): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        runCatching {
            when (profile.protocol) {
                0 -> testWebdav(profile)
                2 -> testLocal(profile)
                else -> testSmb(profile)
            }
        }.getOrElse { false to (it.message ?: "连接失败") }
    }

    /**
     * 上传一本书的已下载章节。返回 (成功标记, 提示)。
     */
    suspend fun uploadBook(
        profile: NasProfileEntity,
        book: Book,
        epsIds: List<String>,
        useCbz: Boolean,
        onProgress: (String) -> Unit = {},
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val options = parseOptions(profile.optionsJson)
        val dirMode = options["dirMode"]?.toIntOrNull() ?: 1
        val baseTitle = ImageFormats.sanitizeName(book.title)
        val dateDir = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val remoteRoot = buildString {
            if (profile.path.isNotBlank()) append(profile.path.trim('/')).append('/')
            when (dirMode) {
                1 -> append(baseTitle).append('/')
                2 -> append(dateDir).append('/').append(baseTitle).append('/')
                else -> Unit
            }
        }
        var uploaded = 0
        val multi = epsIds.size > 1
        for (epsId in epsIds) {
            onProgress("打包 $epsId…")
            val zip = buildZip(book, epsId, useCbz) ?: continue
            val epsTitle = ImageFormats.sanitizeName(
                downloadDao.eps(book.id, epsId)?.title ?: epsId
            )
            val fileName = if (multi) "${baseTitle}_$epsTitle.${if (useCbz) "cbz" else "zip"}"
            else "$baseTitle.${if (useCbz) "cbz" else "zip"}"
            onProgress("上传 $fileName…")
            val result = when (profile.protocol) {
                0 -> uploadWebdav(profile, remoteRoot, fileName, zip)
                2 -> uploadLocal(profile, remoteRoot, fileName, zip)
                else -> uploadSmb(profile, remoteRoot, fileName, zip)
            }
            zip.delete()
            if (!result.first) {
                return@withContext false to "上传失败：${result.second}"
            }
            uploaded++
            dao.insertUpload(
                NasUploadEntity(
                    nasId = profile.id,
                    bookId = book.id,
                    title = "${book.title} / $epsTitle",
                    epsIdsJson = "[\"$epsId\"]",
                    status = "Success",
                    message = "$remoteRoot$fileName",
                    tick = System.currentTimeMillis(),
                )
            )
        }
        return@withContext if (uploaded > 0) true to "已上传 $uploaded 个章节" else false to "没有可上传的已下载章节"
    }

    private suspend fun buildZip(book: Book, epsId: String, useCbz: Boolean): File? {
        val pages = downloads.offlinePages(book.id, epsId) ?: return null
        if (pages.isEmpty()) return null
        val file = File(zipDir, "${System.nanoTime()}.zip")
        runCatching {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(file))).use { zos ->
                pages.forEachIndexed { index, relative ->
                    val bytes = storage.read(relative) ?: return@forEachIndexed
                    val ext = relative.substringAfterLast('.', "jpg")
                    zos.putNextEntry(ZipEntry("%04d.%s".format(index + 1, ext)))
                    zos.write(bytes)
                    zos.closeEntry()
                }
                if (useCbz) {
                    val xml = buildComicInfo(book, epsId, pages.size)
                    zos.putNextEntry(ZipEntry("ComicInfo.xml"))
                    zos.write(xml.toByteArray())
                    zos.closeEntry()
                }
            }
        }.getOrElse {
            file.delete()
            return null
        }
        return file
    }

    private fun buildComicInfo(book: Book, epsId: String, picNum: Int): String {
        val writer = book.authors.firstOrNull().orEmpty()
        val tags = book.tags.joinToString(",")
        val isNotH = book.tags.any { it.contains("无h", true) || it.contains("無h", true) }
        val isColor = book.tags.any { it.contains("全彩", true) || it.contains("cosplay", true) }
        val isCos = book.tags.any { it.contains("cosplay", true) }
        val number = book.eps.indexOfFirst { it.epsId == epsId }.let { if (it >= 0) it + 1 else 1 }
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
            append("<ComicInfo>\n")
            append("<Title>${escapeXml(book.title)}</Title>\n")
            append("<Publisher>JMComic</Publisher>\n")
            append("<Writer>${escapeXml(writer)}</Writer>\n")
            append("<Summary>${escapeXml(book.description)}</Summary>\n")
            append("<BookId>${book.id}</BookId>\n")
            append("<Series>${escapeXml(book.title)}</Series>\n")
            append("<Number>$number</Number>\n")
            append("<Count>${book.eps.size}</Count>\n")
            append("<Genre>${escapeXml(book.category)}</Genre>\n")
            append("<Tags>${escapeXml(tags)}</Tags>\n")
            append("<AgeRating>${if (isNotH) "Everyone" else "R18+"}</AgeRating>\n")
            append("<PageCount>$picNum</PageCount>\n")
            append("<BlackAndWhite>${if (isColor) "No" else "Yes"}</BlackAndWhite>\n")
            append("<Manga>${if (isCos) "No" else "Yes"}</Manga>\n")
            append("</ComicInfo>\n")
        }
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    // ---------------- WebDAV ----------------

    private fun testWebdav(profile: NasProfileEntity): Pair<Boolean, String> {
        val url = webdavBase(profile)
        val request = Request.Builder()
            .url(url)
            .method("PROPFIND", "".toRequestBody())
            .header("Depth", "0")
            .apply { basicAuth(profile) }
            .build()
        return runCatching {
            http.newCall(request).execute().use { response ->
                if (response.code in 200..299 || response.code == 207) {
                    true to "连接成功"
                } else {
                    false to "HTTP ${response.code}"
                }
            }
        }.getOrElse { false to (it.message ?: "连接失败") }
    }

    private fun uploadWebdav(
        profile: NasProfileEntity,
        remoteRoot: String,
        fileName: String,
        file: File,
    ): Pair<Boolean, String> {
        val base = webdavBase(profile)
        runCatching { ensureWebdavDirs(base, remoteRoot) }
        val url = base.trimEnd('/') + "/" + remoteRoot.trim('/') + "/" +
            Uri.encode(fileName)
        val request = Request.Builder()
            .url(url)
            .put(file.readBytes().toRequestBody("application/octet-stream".toMediaType()))
            .apply { basicAuth(profile) }
            .build()
        return runCatching {
            http.newCall(request).execute().use { response ->
                if (response.code in 200..299) true to "ok" else false to "HTTP ${response.code}"
            }
        }.getOrElse { false to (it.message ?: "上传失败") }
    }

    private fun ensureWebdavDirs(base: String, path: String) {
        var current = base.trimEnd('/')
        path.trim('/').split('/').filter { it.isNotBlank() }.forEach { segment ->
            if (segment.isBlank()) return@forEach
            current = "$current/${Uri.encode(segment)}"
            val request = Request.Builder()
                .url(current)
                .method("MKCOL", "".toRequestBody())
                .build()
            runCatching { http.newCall(request).execute().close() }
        }
    }

    private fun webdavBase(profile: NasProfileEntity): String {
        var host = profile.host.trim().trimEnd('/')
        if (!host.startsWith("http://") && !host.startsWith("https://")) {
            host = "http://$host"
        }
        if (profile.port > 0 && !host.matches(Regex(".*:\\d+$"))) {
            val scheme = host.substringBefore("://")
            val rest = host.substringAfter("://")
            host = "$scheme://$rest:${profile.port}"
        }
        return host
    }

    private fun Request.Builder.basicAuth(profile: NasProfileEntity): Request.Builder {
        if (profile.user.isNotBlank()) {
            header("Authorization", Credentials.basic(profile.user, passwordOf(profile)))
        }
        return this
    }

    // ---------------- SMB ----------------

    private fun smbContext(profile: NasProfileEntity): jcifs.CIFSContext {
        val props = Properties().apply {
            put("jcifs.smb.client.username", profile.user)
            put("jcifs.smb.client.password", passwordOf(profile))
            put("jcifs.smb.client.minVersion", if (profile.protocol == 3) "SMB300" else "SMB202")
            put("jcifs.smb.client.maxVersion", "SMB311")
            put("jcifs.smb.client.dfs.disabled", "true")
            put("jcifs.smb.client.useExtendedSecurity", "true")
        }
        return jcifs.context.BaseContext(jcifs.config.PropertyConfiguration(props))
    }

    private fun smbUrl(profile: NasProfileEntity, relative: String = ""): String {
        var host = profile.host.trim()
        host = host.removePrefix("smb://").trimEnd('/')
        host = host.removePrefix("\\\\").replace('\\', '/')
        val portPart = if (profile.port > 0) ":${profile.port}" else ""
        val path = buildString {
            if (profile.path.isNotBlank()) append(profile.path.trim('/')).append('/')
            if (relative.isNotBlank()) append(relative.trim('/'))
        }
        return "smb://$host$portPart/$path"
    }

    private fun testSmb(profile: NasProfileEntity): Pair<Boolean, String> = runCatching {
        val ctx = smbContext(profile)
        val file = jcifs.smb.SmbFile(smbUrl(profile), ctx)
        if (file.exists()) true to "连接成功" else true to "连接成功（目录不存在，上传时创建）"
    }.getOrElse { false to (it.message ?: "SMB 连接失败") }

    private fun uploadSmb(
        profile: NasProfileEntity,
        remoteRoot: String,
        fileName: String,
        file: File,
    ): Pair<Boolean, String> = runCatching {
        val ctx = smbContext(profile)
        val dir = jcifs.smb.SmbFile(smbUrl(profile, remoteRoot), ctx)
        if (!dir.exists()) dir.mkdirs()
        val target = jcifs.smb.SmbFile(dir, fileName)
        target.outputStream.use { output -> file.inputStream().use { it.copyTo(output) } }
        true to "ok"
    }.getOrElse { false to (it.message ?: "SMB 上传失败") }

    // ---------------- 本地目录 ----------------

    private fun testLocal(profile: NasProfileEntity): Pair<Boolean, String> = runCatching {
        val uri = Uri.parse(profile.host)
        val tree = DocumentFile.fromTreeUri(context, uri)
        if (tree != null && tree.exists()) true to "连接成功" else false to "目录不可用"
    }.getOrElse { false to (it.message ?: "目录不可用") }

    private fun uploadLocal(
        profile: NasProfileEntity,
        remoteRoot: String,
        fileName: String,
        file: File,
    ): Pair<Boolean, String> = runCatching {
        val uri = Uri.parse(profile.host)
        var dir = DocumentFile.fromTreeUri(context, uri) ?: return@runCatching false to "目录不可用"
        for (segment in remoteRoot.trim('/').split('/').filter { it.isNotBlank() }) {
            dir = dir.findFile(segment) ?: dir.createDirectory(segment) ?: return@runCatching false to "无法创建目录"
        }
        val existing = dir.findFile(fileName)
        existing?.delete()
        val doc = dir.createFile("application/zip", fileName) ?: return@runCatching false to "无法创建文件"
        context.contentResolver.openOutputStream(doc.uri)?.use { output ->
            file.inputStream().use { it.copyTo(output) }
        } ?: return@runCatching false to "写入失败"
        true to "ok"
    }.getOrElse { false to (it.message ?: "本地写入失败") }

    private fun parseOptions(json: String): Map<String, String> = runCatching {
        val element = kotlinx.serialization.json.Json.parseToJsonElement(json)
        (element as? kotlinx.serialization.json.JsonObject)?.mapValues {
            (it.value as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
        } ?: emptyMap()
    }.getOrDefault(emptyMap())
}
