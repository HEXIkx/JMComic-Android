package com.jmcomic.android.data.repo

import com.jmcomic.android.core.model.CommentPage
import com.jmcomic.android.core.model.FavoritePage
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmApiSpec
import com.jmcomic.android.core.net.JmMethod
import com.jmcomic.android.core.net.SessionStore
import com.jmcomic.android.core.parse.JmParser
import com.jmcomic.android.core.protocol.JmException
import com.jmcomic.android.core.protocol.apiLang
import com.jmcomic.android.data.settings.SettingsRepository

/** 评论：漫画评论、我的评论、发表评论。 */
class CommentRepository(
    private val api: JmApiClient,
    private val settings: SettingsRepository,
    private val session: SessionStore,
) {
    private fun lang(): String = settings.current().apiLang()

    suspend fun bookComments(bookId: String, mode: String, page: Int): CommentPage {
        val params = mutableMapOf(
            "mode" to mode,
            "page" to page.toString(),
            "lang" to lang(),
        )
        if (bookId.isNotBlank()) params["aid"] = bookId
        val data = api.data(JmApiSpec("/forum", params))
        return JmParser.parseComments(data)
    }

    suspend fun myComments(page: Int): CommentPage {
        val uid = session.current()?.uid ?: throw JmException.AuthRequired()
        val params = mapOf(
            "mode" to "undefined",
            "uid" to uid,
            "page" to page.toString(),
            "lang" to lang(),
        )
        val data = api.data(JmApiSpec("/forum", params))
        return JmParser.parseComments(data)
    }

    suspend fun sendComment(bookId: String, content: String, commentId: String = ""): String {
        val params = mutableMapOf(
            "comment" to content,
            "aid" to bookId,
        )
        if (commentId.isNotBlank()) params["comment_id"] = commentId
        val data = api.data(JmApiSpec("/comment", params, method = JmMethod.POST))
        return JmParser.parseMessage(data)
    }
}

/** 远端收藏（账号收藏）与文件夹操作。 */
class FavoriteRepository(
    private val api: JmApiClient,
    private val settings: SettingsRepository,
) {
    private fun lang(): String = settings.current().apiLang()

    suspend fun page(page: Int, folderId: String = "", sort: String = "mr"): FavoritePage {
        val params = mutableMapOf(
            "page" to page.toString(),
            "folder_id" to folderId.ifBlank { "0" },
            "o" to sort,
            "lang" to lang(),
        )
        val data = api.data(JmApiSpec("/favorite", params))
        return JmParser.parseFavorite(data)
    }

    suspend fun addFolder(name: String): Pair<Boolean, String> =
        api.statusMessage(
            JmApiSpec(
                "/favorite_folder",
                mapOf("folder_name" to name, "type" to "add"),
                method = JmMethod.POST,
            )
        )

    suspend fun delFolder(fid: String): Pair<Boolean, String> =
        api.statusMessage(
            JmApiSpec(
                "/favorite_folder",
                mapOf("folder_id" to fid, "type" to "del"),
                method = JmMethod.POST,
            )
        )

    suspend fun moveBook(bookId: String, fid: String): Pair<Boolean, String> =
        api.statusMessage(
            JmApiSpec(
                "/favorite_folder",
                mapOf("folder_id" to fid, "type" to "move", "aid" to bookId),
                method = JmMethod.POST,
            )
        )
}
