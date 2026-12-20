package com.jmcomic.android.core

import com.jmcomic.android.core.util.HtmlText
import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlTextTest {

    private fun emoji(codePoint: Int): String = String(Character.toChars(codePoint))

    @Test
    fun stripsTagsKeepsLineBreaks() {
        val html = "<div style='flex-direction:row;'>第一行<br>第二行</div><div>第三行</div>"
        assertEquals("第一行\n第二行\n第三行", HtmlText.plainText(html))
    }

    @Test
    fun decodesEntitiesIncludingEmoji() {
        assertEquals("A & B " + emoji(128149), HtmlText.plainText("A &amp; B &#128149;"))
    }

    @Test
    fun handlesDoubleEscapedHtml() {
        val html = "&lt;div style='color:red'&gt;第一行&lt;/div&gt;" +
            "&lt;div&gt;&amp;#128149; 第二行&lt;/div&gt;"
        assertEquals("第一行\n" + emoji(128149) + " 第二行", HtmlText.plainText(html))
    }

    @Test
    fun plainTextPassthrough() {
        assertEquals("普通评论", HtmlText.plainText("普通评论"))
    }
}
