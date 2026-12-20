package com.jmcomic.android.data.repo

import com.jmcomic.android.core.model.NotificationPage
import com.jmcomic.android.core.model.TagFavorite
import com.jmcomic.android.core.model.TrackingPage
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmApiSpec
import com.jmcomic.android.core.net.JmMethod
import com.jmcomic.android.core.parse.JmParser
import com.jmcomic.android.core.protocol.JmException
import com.jmcomic.android.core.protocol.apiLang
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** 通知、连载跟踪、收藏标签等账号社交接口（对齐 JMComic-Api-Java）。 */
class SocialRepository(
    private val api: JmApiClient,
    private val settings: SettingsRepository,
) {
    private fun lang(): String = settings.current().apiLang()

    suspend fun notifications(): NotificationPage =
        JmParser.parseNotifications(api.data(JmApiSpec("/notifications", mapOf("lang" to lang()))))

    suspend fun unreadCount(): Int {
        val data = api.data(JmApiSpec("/notifications/unreadCount", mapOf("lang" to lang())))
        return when (data) {
            is JsonPrimitive -> data.content.toIntOrNull() ?: 0
            is JsonObject -> {
                (data["count"] as? JsonPrimitive)?.content?.toIntOrNull()
                    ?: (data["unread"] as? JsonPrimitive)?.content?.toIntOrNull()
                    ?: 0
            }
            else -> 0
        }
    }

    /** 服务端可能返回空 body（如标记已读、跟踪设置），HTTP 200 即视为成功。 */
    private suspend fun fire(spec: JmApiSpec) {
        try {
            api.data(spec)
        } catch (e: JmException.Parse) {
            // 空响应/非 JSON 响应，按成功处理
        }
    }

    suspend fun markNotification(id: String, read: Boolean = true) {
        fire(
            JmApiSpec(
                "/notifications",
                mapOf("id" to id, "read" to if (read) "true" else "false"),
                method = JmMethod.POST,
            )
        )
    }

    suspend fun trackingStatus(bookId: String): Boolean {
        val data = api.data(JmApiSpec("/album_sertracking", mapOf("id" to bookId)))
        return when (data) {
            is JsonPrimitive -> data.content.equals("true", ignoreCase = true)
            else -> false
        }
    }

    suspend fun setTracking(bookId: String) {
        fire(JmApiSpec("/album_sertracking", mapOf("id" to bookId), method = JmMethod.POST))
    }

    suspend fun trackingList(page: Int = 1): TrackingPage {
        val data = api.data(
            JmApiSpec("/album_tracking", mapOf("page" to page.toString()), method = JmMethod.POST)
        )
        return JmParser.parseTracking(data)
    }

    suspend fun tagFavorites(): List<TagFavorite> =
        JmParser.parseTagFavorites(api.data(JmApiSpec("/tags_favorite")))

    suspend fun updateTags(type: String, tags: List<String>) {
        fire(
            JmApiSpec(
                "/tags_favorite_update",
                mapOf("type" to type, "tags" to tags.joinToString(",")),
                method = JmMethod.POST,
            )
        )
    }
}
