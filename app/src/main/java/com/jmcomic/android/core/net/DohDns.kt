package com.jmcomic.android.core.net

import com.jmcomic.android.core.protocol.JmConstants
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * DoH 解析（application/dns-json）。仅当设置开启且域名不是 IP 字面量时使用；
 * 解析失败回落到系统 DNS，避免 DoH 服务器不可用导致整个应用断网。
 */
class DohDns(
    private val settings: SettingsRepository,
    private val bootstrap: () -> OkHttpClient,
) : Dns {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override fun lookup(hostname: String): List<InetAddress> {
        val s = settings.current()
        if (s.EnableDoh == 0 || hostname.isIpLiteral()) {
            return Dns.SYSTEM.lookup(hostname)
        }
        val servers = buildList {
            if (s.DohAddress.isNotBlank()) add(s.DohAddress.trim())
            addAll(JmConstants.DOH_URLS)
        }.distinct()

        for (server in servers) {
            val addresses = runCatching { lookupVia(server, hostname) }.getOrNull()
            if (!addresses.isNullOrEmpty()) return addresses
        }
        return Dns.SYSTEM.lookup(hostname)
    }

    private fun lookupVia(server: String, hostname: String): List<InetAddress> {
        val separator = if ('?' in server) '&' else '?'
        val url = "$server${separator}name=$hostname&type=A"
        val request = Request.Builder()
            .url(url)
            .header("accept", "application/dns-json")
            .build()
        bootstrap().newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val text = response.body?.string() ?: return emptyList()
            val obj = json.parseToJsonElement(text).jsonObject
            val answers = obj["Answer"] as? JsonArray ?: return emptyList()
            val result = mutableListOf<InetAddress>()
            for (answer in answers) {
                val item = answer as? JsonObject ?: continue
                val type = item["type"]?.jsonPrimitive?.content?.toIntOrNull() ?: -1
                if (type != 1 && type != 28) continue
                val data = item["data"]?.jsonPrimitive?.content ?: continue
                runCatching { InetAddress.getByName(data) }.getOrNull()?.let { result.add(it) }
            }
            return result
        }
    }

    private fun String.isIpLiteral(): Boolean {
        if (isEmpty()) return false
        if (':' in this) return runCatching { InetAddress.getByName(this) }.isSuccess
        val parts = split('.')
        return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
    }

    companion object {
        fun bootstrapClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }
}
