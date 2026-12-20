package com.jmcomic.android.ui.settings

import android.content.Context
import android.net.Uri
import java.io.File

/** 导入本地字体文件到应用私有目录；返回字体文件名（不含扩展名）。 */
object FontImporter {
    fun importFont(context: Context, uri: Uri): String? {
        val displayName = queryDisplayName(context, uri) ?: "font_${System.currentTimeMillis()}.ttf"
        val extension = displayName.substringAfterLast('.', "ttf").lowercase()
        if (extension !in setOf("ttf", "otf", "ttc")) return null
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        val safeBase = displayName.substringBeforeLast('.').replace(Regex("[^\\w\\u4e00-\\u9fa5-]"), "_")
        val target = File(dir, "$safeBase.$extension")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            target.name
        }.getOrNull()
    }

    fun fontFile(context: Context, name: String): File? {
        if (name.isBlank()) return null
        val file = File(File(context.filesDir, "fonts"), name)
        return file.takeIf { it.isFile }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        val projection = arrayOf(android.provider.OpenableColumns.DISPLAY_NAME)
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
