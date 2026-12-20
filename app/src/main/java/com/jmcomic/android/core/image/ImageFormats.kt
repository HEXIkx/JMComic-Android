package com.jmcomic.android.core.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.data.settings.AppSettings
import java.io.ByteArrayOutputStream

/** 图片格式识别/转换（下载落盘与格式转换规则用）。 */
object ImageFormats {

    private val KNOWN = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "jxl", "avif", "apng")

    fun detect(bytes: ByteArray): String {
        if (bytes.size < 12) return "unknown"
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return "jpg"
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()) return "png"
        if (bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte()) return "gif"
        if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return "webp"
        if (bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) return "bmp"
        // JPEG XL: FF 0A 或 0000 000C 4A584C20
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0x0A.toByte()) return "jxl"
        if (bytes.size > 12 && bytes[4] == 'J'.code.toByte() && bytes[8] == 'J'.code.toByte()) return "jxl"
        // AVIF/HEIF: ....ftyp
        if (bytes.size > 12 && bytes[4] == 'f'.code.toByte() && bytes[8] == 'a'.code.toByte()) return "avif"
        return "unknown"
    }

    fun normalize(fmt: String): String = when (fmt.lowercase()) {
        "jpeg" -> "jpg"
        "jxl" -> "jxl"
        else -> fmt.lowercase().ifBlank { "jpg" }
    }

    fun extensionOf(bytes: ByteArray): String {
        val fmt = normalize(detect(bytes))
        return if (fmt == "unknown") "jpg" else fmt
    }

    /**
     * 按格式转换规则选出目标格式。rules 形如 "1,*，webp"（桌面 DownloadConvertFmt 的
     * "type,src,dst" 以 ":" 连接）。超分类规则（type=2）已随超分功能移除。
     */
    fun targetFormat(rules: String, sourceFormat: String): String {
        if (rules.isBlank()) return sourceFormat
        val source = normalize(sourceFormat)
        for (entry in rules.split(':')) {
            val parts = entry.split(',')
            if (parts.size < 3) continue
            val type = parts[0].trim().toIntOrNull() ?: continue
            if (type == 2) continue
            val src = parts[1].trim().lowercase()
            val dst = normalize(parts[2].trim())
            if (src != "*" && normalize(src) != source) continue
            if (dst in setOf("jpg", "png", "webp")) return dst
        }
        return sourceFormat
    }

    /** 把位图编码为目标格式；不支持的目标格式返回 null。 */
    fun encode(bitmap: Bitmap, target: String): ByteArray? {
        val out = ByteArrayOutputStream()
        return runCatching {
            when (normalize(target)) {
                "jpg" -> {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    out.toByteArray()
                }
                "png" -> {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.toByteArray()
                }
                "webp" -> {
                    bitmap.compress(Bitmap.CompressFormat.WEBP, 90, out)
                    out.toByteArray()
                }
                else -> null
            }
        }.getOrNull()
    }

    fun decode(bytes: ByteArray, sample: Int = 1): Bitmap? = runCatching {
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }.getOrNull()

    /** 文件名清洗，规则与桌面 ToolUtil.GetCanSaveName 对齐。 */
    fun sanitizeName(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|\\u0000\\t\\r\\n]"), "")
            .trim()
            .trimEnd('.')
        return cleaned.take(80).ifBlank { "未命名" }
    }

    fun bookDirectory(book: Book, saveNameType: Int): String {
        val title = sanitizeName(book.title.ifBlank { book.id })
        val author = sanitizeName(book.authorText).takeIf { it.isNotBlank() && it != "未命名" }
        return when (saveNameType) {
            1 -> if (author != null) sanitizeName("[$author]$title") else title
            2 -> if (author != null) "$author/$title" else "default/$title"
            else -> title
        }
    }

    fun pageName(index: Int, ext: String): String = "%04d.%s".format(index + 1, ext)
}
