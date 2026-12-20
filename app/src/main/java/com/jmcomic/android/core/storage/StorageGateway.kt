package com.jmcomic.android.core.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 下载图片的读写抽象：默认写应用私有外部目录；用户选择目录后写 SAF 树。
 * 相对路径形如 commies/<作品目录>/<章节目录>/0001.jpg。
 */
class StorageGateway(
    private val context: Context,
    private val settings: SettingsRepository,
) {
    private val internalRoot: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "commies")

    fun rootPathLabel(): String {
        val savePath = settings.current().SavePath
        return if (savePath.startsWith("content://")) savePath else internalRoot.absolutePath
    }

    suspend fun write(relativePath: String, data: ByteArray): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val parts = relativePath.trim('/').split('/')
            val savePath = settings.current().SavePath
            if (savePath.startsWith("content://")) {
                writeSaf(savePath, parts, data)
            } else {
                writeInternal(parts, data)
            }
        }.getOrDefault(false)
    }

    suspend fun read(relativePath: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val parts = relativePath.trim('/').split('/')
            val savePath = settings.current().SavePath
            if (savePath.startsWith("content://")) readSaf(savePath, parts) else readInternal(parts)
        }.getOrNull()
    }

    suspend fun exists(relativePath: String): Boolean = read(relativePath) != null

    suspend fun deleteDirectory(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val parts = relativePath.trim('/').split('/')
            val savePath = settings.current().SavePath
            if (savePath.startsWith("content://")) {
                val tree = DocumentFile.fromTreeUri(context, Uri.parse(savePath)) ?: return@runCatching false
                var dir = tree
                for (part in parts.dropLast(1)) {
                    dir = dir.findFile(part) ?: return@runCatching false
                }
                dir.findFile(parts.last())?.delete() ?: false
            } else {
                val file = File(internalRoot, relativePath.trim('/'))
                file.deleteRecursively()
            }
        }.getOrDefault(false)
    }

    private fun writeInternal(parts: List<String>, data: ByteArray): Boolean {
        val file = File(internalRoot, parts.joinToString(File.separator))
        file.parentFile?.mkdirs()
        file.writeBytes(data)
        return true
    }

    private fun readInternal(parts: List<String>): ByteArray? {
        val file = File(internalRoot, parts.joinToString(File.separator))
        return if (file.isFile) file.readBytes() else null
    }

    private fun writeSaf(treeUri: String, parts: List<String>, data: ByteArray): Boolean {
        val tree = DocumentFile.fromTreeUri(context, Uri.parse(treeUri)) ?: return false
        var dir = tree
        for (i in 0 until parts.size - 1) {
            val name = parts[i]
            dir = dir.findFile(name) ?: dir.createDirectory(name) ?: return false
        }
        val fileName = parts.last()
        dir.findFile(fileName)?.delete()
        val file = dir.createFile(mimeOf(fileName), fileName) ?: return false
        context.contentResolver.openOutputStream(file.uri)?.use { it.write(data) } ?: return false
        return true
    }

    private fun readSaf(treeUri: String, parts: List<String>): ByteArray? {
        val tree = DocumentFile.fromTreeUri(context, Uri.parse(treeUri)) ?: return null
        var dir = tree
        for (i in 0 until parts.size - 1) {
            dir = dir.findFile(parts[i]) ?: return null
        }
        val file = dir.findFile(parts.last()) ?: return null
        return context.contentResolver.openInputStream(file.uri)?.use { it.readBytes() }
    }

    private fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "avif" -> "image/avif"
        "jxl" -> "image/jxl"
        "bmp" -> "image/bmp"
        "apng" -> "image/apng"
        else -> "application/octet-stream"
    }
}
