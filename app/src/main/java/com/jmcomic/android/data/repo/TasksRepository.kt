package com.jmcomic.android.data.repo

import com.jmcomic.android.core.model.TaskList
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmApiSpec
import com.jmcomic.android.core.net.JmMethod
import com.jmcomic.android.core.parse.JmParser
import com.jmcomic.android.core.protocol.JmException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 任务中心与金币商店（对齐 JMComic-Api-Java：/tasks、/coin、/coin_buy_charge、/ad_free）。 */
class TasksRepository(private val api: JmApiClient) {

    suspend fun tasks(type: String = "", filter: String = ""): TaskList {
        val data = api.data(JmApiSpec("/tasks", mapOf("type" to type, "filter" to filter)))
        return JmParser.parseTasks(data)
    }

    /** 领取任务奖励；服务端参数名在不同版本有 id/task_id 两种，失败时回退重试。 */
    suspend fun claim(taskId: String): String {
        val first = runCatching { claimWith("id", taskId) }
        return first.getOrElse { error ->
            if (error is JmException.Api) {
                runCatching { claimWith("task_id", taskId) }.getOrElse { throw error }
            } else {
                throw error
            }
        }
    }

    private suspend fun claimWith(key: String, taskId: String): String {
        val data = api.data(JmApiSpec("/tasks", mapOf(key to taskId), method = JmMethod.POST))
        return messageOf(data) ?: "领取成功"
    }

    suspend fun coinShop(): JsonElement {
        val post = runCatching {
            api.data(JmApiSpec("/coin", mapOf("type" to "1"), method = JmMethod.POST))
        }
        return post.getOrElse { api.data(JmApiSpec("/coin", mapOf("type" to "1"))) }
    }

    suspend fun chargeCoins(): String = api.message(JmApiSpec("/coin_buy_charge", emptyMap(), method = JmMethod.POST))

    suspend fun setAdFree(body: Map<String, String>): String =
        api.message(JmApiSpec("/ad_free", body, method = JmMethod.POST))

    private fun messageOf(data: JsonElement): String? {
        val o = data as? JsonObject ?: return null
        val msg = (o["msg"] as? JsonPrimitive)?.content
        val status = (o["status"] as? JsonPrimitive)?.content
        if (!status.isNullOrBlank() && !status.equals("ok", true) && !status.equals("success", true)) {
            throw JmException.Api(400, msg?.ifBlank { "操作失败" } ?: "操作失败")
        }
        return msg
    }
}
