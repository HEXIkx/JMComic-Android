package com.jmcomic.android.data.repo

import com.jmcomic.android.core.model.BookDetailResult
import com.jmcomic.android.core.model.EpsPage
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmApiSpec
import com.jmcomic.android.core.net.JmMethod
import com.jmcomic.android.core.parse.JmParser
import com.jmcomic.android.core.protocol.JmException
import com.jmcomic.android.core.protocol.apiLang
import com.jmcomic.android.data.settings.SettingsRepository

/** 漫画详情、章节图片、收藏、购买。 */
class BookRepository(
    private val api: JmApiClient,
    private val settings: SettingsRepository,
) {
    private fun lang(): String = settings.current().apiLang()

    suspend fun detail(bookId: String): BookDetailResult {
        val data = api.data(
            JmApiSpec(
                "/album",
                mapOf("id" to bookId, "lang" to lang(), "comicName" to ""),
            )
        )
        return JmParser.parseBookDetail(data)
    }

    /** 章节图片列表；scramble_id 为 0 时由调用方再请求 /chapter_view_template。 */
    suspend fun pages(epsId: String): EpsPage {
        val data = api.data(
            JmApiSpec(
                "/comic_read",
                mapOf("id" to epsId, "lang" to lang()),
            )
        )
        return JmParser.parseComicRead(data, epsId)
    }

    suspend fun scrambleId(epsId: String): Long {
        val html = api.rawText(
            JmApiSpec(
                path = "/chapter_view_template",
                params = mapOf(
                    "id" to epsId,
                    "mode" to "vertical",
                    "page" to "0",
                    "app_img_shunt" to "NaN",
                ),
                contentToken = true,
            )
        )
        return JmParser.parseScrambleId(html)
    }

    suspend fun toggleFavorite(bookId: String): Pair<Boolean, String> =
        api.statusMessage(
            JmApiSpec(
                "/favorite",
                mapOf("aid" to bookId),
                method = JmMethod.POST,
            )
        )

    /**
     * 点赞/取消点赞（爱心）—— 对齐 JMComic-Api-Java 的 JmApiClient.toggleAlbumLike：
     * POST /like，只传 id；解密后的 data 为 {code:200,msg,status}，需校验 status == "success"。
     */
    suspend fun toggleLike(bookId: String): String {
        val data = api.data(JmApiSpec("/like", mapOf("id" to bookId), method = JmMethod.POST))
        val status = (data as? kotlinx.serialization.json.JsonObject)
            ?.let { it["status"]?.let { v -> (v as? kotlinx.serialization.json.JsonPrimitive)?.content } }
            .orEmpty()
        val msg = (data as? kotlinx.serialization.json.JsonObject)
            ?.let { it["msg"]?.let { v -> (v as? kotlinx.serialization.json.JsonPrimitive)?.content } }
            .orEmpty()
        if (!status.equals("success", ignoreCase = true)) {
            throw JmException.Api(400, msg.ifBlank { "点赞失败" })
        }
        return msg.ifBlank { "点赞成功" }
    }

    suspend fun buy(bookId: String): String =
        api.message(JmApiSpec("/coin_buy_comics", mapOf("id" to bookId)))
}
