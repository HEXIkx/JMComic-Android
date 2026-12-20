package com.jmcomic.android.core

import com.jmcomic.android.core.image.ImageFormats
import com.jmcomic.android.core.model.Book
import org.junit.Assert.assertEquals
import org.junit.Test

class ImageFormatsTest {

    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(16) { index -> if (index < values.size) values[index].toByte() else 0 }

    @Test
    fun detectsCommonSignatures() {
        assertEquals("jpg", ImageFormats.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0)))
        assertEquals("png", ImageFormats.detect(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A)))
        assertEquals("gif", ImageFormats.detect(bytes('G'.code, 'I'.code, 'F'.code, '8'.code)))
        assertEquals("bmp", ImageFormats.detect(bytes('B'.code, 'M'.code)))
        assertEquals("jxl", ImageFormats.detect(bytes(0xFF, 0x0A)))
        assertEquals("unknown", ImageFormats.detect(bytes(1, 2, 3)))
    }

    @Test
    fun detectsWebp() {
        val data = ByteArray(16)
        data[0] = 'R'.code.toByte()
        data[1] = 'I'.code.toByte()
        data[8] = 'W'.code.toByte()
        data[11] = 'P'.code.toByte()
        assertEquals("webp", ImageFormats.detect(data))
    }

    @Test
    fun normalizeAliases() {
        assertEquals("jpg", ImageFormats.normalize("JPEG"))
        assertEquals("webp", ImageFormats.normalize("WEBP"))
        assertEquals("jpg", ImageFormats.normalize(""))
    }

    @Test
    fun targetFormatUsesDownloadRulesOnly() {
        // type=1 下载规则生效
        assertEquals("webp", ImageFormats.targetFormat("1,*,webp", "jpg"))
        // 源格式不匹配时保持原格式
        assertEquals("png", ImageFormats.targetFormat("1,jpg,webp", "png"))
        // 超分类规则（type=2）已被移除，不再生效
        assertEquals("jpg", ImageFormats.targetFormat("2,*,webp", "jpg"))
        // 空规则/非法规则回退
        assertEquals("jpg", ImageFormats.targetFormat("", "jpg"))
        assertEquals("jpg", ImageFormats.targetFormat("bad", "jpg"))
    }

    @Test
    fun sanitizeNameRemovesReservedChars() {
        assertEquals("abcc", ImageFormats.sanitizeName("a/b:c*?\"<>|c"))
        assertEquals("未命名", ImageFormats.sanitizeName("   "))
        assertEquals(80, ImageFormats.sanitizeName("书".repeat(200)).length)
        assertEquals("末尾点", ImageFormats.sanitizeName("末尾点..."))
    }

    @Test
    fun bookDirectoryFollowsSaveNameType() {
        val book = Book(
            id = "1", title = "标题", authors = listOf("作者"),
        )
        assertEquals("标题", ImageFormats.bookDirectory(book, 0))
        assertEquals("[作者]标题", ImageFormats.bookDirectory(book, 1))
        assertEquals("作者/标题", ImageFormats.bookDirectory(book, 2))
        assertEquals("0001.webp", ImageFormats.pageName(0, "webp"))
        assertEquals("0012.jpg", ImageFormats.pageName(11, "jpg"))
    }
}
