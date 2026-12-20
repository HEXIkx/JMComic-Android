package com.jmcomic.android.core

import com.jmcomic.android.core.parse.JmParser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JmParserTest {

    private val json = Json

    @Test
    fun parseBookListHandlesMissingFields() {
        val element = json.parseToJsonElement(
            """[
              {"id":123,"name":"测试漫画","author":["A","B"],"update_at":1700000000,
               "category":{"title":"同人"},"category_sub":{"title":"汉化"},"tags":["全彩"]},
              {"id":"456","name":"第二本","author":"单人作者"}
            ]"""
        )
        val books = JmParser.parseBookList(element)
        assertEquals(2, books.size)
        assertEquals("123", books[0].id)
        assertEquals(listOf("A", "B"), books[0].authors)
        assertEquals("同人", books[0].category)
        assertEquals("/media/albums/123_3x4.jpg", books[0].coverUrl)
        assertEquals("单人作者", books[1].authorText)
    }

    @Test
    fun parseBookDetailBuildsEpisodes() {
        val element = json.parseToJsonElement(
            """{
              "id":"264793","name":"书名","author":["作者"],"likes":"100","total_views":"200",
              "description":"简介","comment_total":3,"is_favorite":1,"price":2,"purchased":false,
              "tags":["标签"],"works":["作品"],"actors":["人物"],
              "series":[{"id":"1001","name":"上","sort":1},{"id":"1002","name":"下","sort":2}],
              "related_list":[{"id":"999","name":"相关","author":"某人"}]
            }"""
        )
        val result = JmParser.parseBookDetail(element)
        assertEquals(2, result.book.eps.size)
        assertEquals("1001", result.book.eps[0].epsId)
        assertEquals("第2话 下", result.book.eps[1].title)
        assertTrue(result.isFavorite)
        assertEquals(1, result.book.related.size)
        assertEquals(3, result.book.commentTotal)
    }

    @Test
    fun parseComicReadSortsPagesAndStripsQuery() {
        val element = json.parseToJsonElement(
            """{
              "id":"1001","scramble_id":"220980",
              "images":[
                {"page":3,"image":"https://cdn/media/photos/1001/00003.webp?token=1"},
                {"page":1,"image":"https://cdn/media/photos/1001/00001.webp"},
                {"page":2,"image":"https://cdn/media/photos/1001/00002.webp?x=2"}
              ]
            }"""
        )
        val page = JmParser.parseComicRead(element, "1001")
        assertEquals(3, page.pages.size)
        assertEquals("/media/photos/1001/00001.webp", page.pages[0].path)
        assertEquals(220980L, page.scrambleId)
    }

    @Test
    fun parseSearchAndFavorites() {
        val search = JmParser.parseSearch(
            json.parseToJsonElement("""{"total":55,"content":[{"id":"1","name":"A"}]}""")
        )
        assertEquals(55, search.total)
        val favorite = JmParser.parseFavorite(
            json.parseToJsonElement(
                """{"total":10,"count":20,"list":[{"id":"2","name":"B"}],
                   "folder_list":[{"name":"默认","FID":"7"}]}"""
            )
        )
        assertEquals(10, favorite.total)
        assertEquals("7", favorite.folders.first().fid)
    }

    @Test
    fun parseCommentsWithReplies() {
        val page = JmParser.parseComments(
            json.parseToJsonElement(
                """{"total":1,"list":[{"CID":"c1","UID":"u1","username":"用户","content":"内容",
                   "likes":5,"addtime":"2024-01-01","expinfo":{"level":"3","level_name":"LV3"},
                   "photo":"a.png","replys":[{"CID":"c2","username":"回复者","content":"回复"}]}]}"""
            )
        )
        assertEquals(1, page.comments.size)
        assertEquals("用户", page.comments[0].name)
        assertEquals(1, page.comments[0].subComments.size)
        assertEquals("/media/users/a.png", page.comments[0].headUrl)
    }

    @Test
    fun parseUserAndDaily() {
        val user = JmParser.parseUser(
            json.parseToJsonElement(
                """{"uid":"9","username":"账号","level":"4","level_name":"LV4","coin":12,
                   "exp":10,"nextLevelExp":20,"jwttoken":"tok"}"""
            )
        )
        assertEquals("tok", user.token)
        val daily = JmParser.parseDaily(
            json.parseToJsonElement(
                """{"daily_id":8,"makeup_limit":5,"makeup_used":1,
                   "record":[[{"date":"1","signed":true}]]}"""
            )
        )
        assertEquals("8", daily.dailyId)
        assertEquals(true, daily.signMap[1])
    }

    @Test
    fun parseStatusMessageAndWebMessage() {
        val (ok, msg) = JmParser.parseStatusMessage(
            json.parseToJsonElement("""{"status":"ok","msg":"成功"}""")
        )
        assertTrue(ok)
        assertEquals("成功", msg)
        val web = JmParser.parseWebMessage(
            """<script>toastr['success']("注册成功")</script>"""
        )
        assertTrue(web.first)
        assertEquals("注册成功", web.second)
    }

    @Test
    fun parseScrambleIdFromHtml() {
        assertEquals(220980L, JmParser.parseScrambleId("<script>var scramble_id = 220980;</script>"))
        assertEquals(220980L, JmParser.parseScrambleId("no match"))
    }
}
