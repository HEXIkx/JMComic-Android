package com.jmcomic.android.core.util

/**
 * 评论接口返回的是 HTML 片段（<div style=…> 换行、<br>、&amp;、&#128149; 等）。
 * Compose 的 Text 不解析 HTML，需要先转成纯文本，否则会直接显示标签原文。
 * 只做"保留换行 + 去标签 + 解实体"，不保留富文本样式。
 */
object HtmlText {

    private val tag = Regex("<[^>]*>")
    private val entity = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")

    private val named = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to " ",
        "mdash" to "—",
        "ndash" to "–",
        "hellip" to "…",
        "ldquo" to "“",
        "rdquo" to "”",
        "lsquo" to "‘",
        "rsquo" to "’",
        "yen" to "¥",
        "euro" to "€",
        "pound" to "£",
        "cent" to "¢",
        "copy" to "©",
        "reg" to "®",
        "trade" to "™",
        "times" to "×",
        "divide" to "÷",
        "middot" to "·",
        "bull" to "•",
        "laquo" to "«",
        "raquo" to "»",
        "hearts" to "♥",
        "spades" to "♠",
        "clubs" to "♣",
        "diams" to "♦",
        "deg" to "°",
        "plusmn" to "±",
        "frac12" to "½",
        "frac14" to "¼",
        "frac34" to "¾",
        "sect" to "§",
        "para" to "¶",
        "dagger" to "†",
        "prime" to "′",
        "Prime" to "″",
        "oline" to "‾",
        "frasl" to "⁄",
        "ensp" to " ",
        "emsp" to " ",
        "thinsp" to " ",
    )

    fun plainText(html: String): String {
        if (html.isBlank()) return ""
        // 评论接口存在二次转义（&amp;lt;div&amp;gt;、&amp;#128149;）：先解一层实体，
        // 再处理换行/标签，最后再解一层剩余的数值实体，否则会残留 <div> 或 &#128149;。
        var text = decodeEntitiesFully(html)
        text = text
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(div|p|li|tr|h[1-6])>"), "\n")
            .replace(Regex("(?i)<(div|p|li|tr|h[1-6])[^>]*>"), "\n")
        text = tag.replace(text, "")
        text = decodeEntitiesFully(text)
        return text
            .replace("\r\n", "\n")
            .replace(Regex("[ \\t]+\\n"), "\n")
            .replace(Regex("\\n{2,}"), "\n")
            .trim()
    }

    /** 接口存在多重转义（&amp;amp;#128149; 等），循环解到稳定为止。 */
    private fun decodeEntitiesFully(text: String): String {
        var current = text
        repeat(5) {
            val next = decodeEntities(current)
            if (next == current) return current
            current = next
        }
        return current
    }

    private fun decodeEntities(text: String): String = entity.replace(text) { match ->
        val raw = match.groupValues[1]
        named[raw.lowercase()] ?: decodeNumeric(raw) ?: match.value
    }

    private fun decodeNumeric(raw: String): String? = runCatching {
        val code = when {
            raw.startsWith("#x", ignoreCase = true) -> raw.substring(2).toInt(16)
            raw.startsWith("#") -> raw.substring(1).toInt()
            else -> return null
        }
        String(Character.toChars(code))
    }.getOrNull()
}
