package com.jmcomic.android.core.net

import android.content.Context
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.io.File

/**
 * 持久化 CookieJar。登录/注册/网页验证依赖 Cookie，API 请求不依赖。
 * 只保存必要的 Cookie 字段，避免序列化 okhttp 内部结构。
 */
class JmCookieJar(context: Context) : CookieJar {

    private val file = File(context.filesDir, "cookies.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    private data class StoredCookie(
        val name: String,
        val value: String,
        val domain: String,
        val path: String,
        val expiresAt: Long,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean,
    )

    private val cookies: MutableMap<String, MutableList<StoredCookie>> = load()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            val host = url.host
            val list = this.cookies.getOrPut(host) { mutableListOf() }
            for (cookie in cookies) {
                list.removeAll { it.name == cookie.name && it.path == cookie.path }
                list.add(cookie.toStored())
            }
            persist()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val host = url.host
            val result = mutableListOf<Cookie>()
            // 匹配当前域名及其父域
            cookies.forEach { (domain, list) ->
                if (host == domain || host.endsWith(".$domain")) {
                    list.removeAll { it.expiresAt in 1..now }
                    for (stored in list) {
                        if (url.encodedPath.startsWith(stored.path)) {
                            result.add(stored.toCookie())
                        }
                    }
                }
            }
            return result
        }
    }

    fun snapshot(): Map<String, String> = synchronized(lock) {
        cookies.values.flatten().associate { it.name to it.value }
    }

    /** 手工写入 Cookie（例如 API 登录响应里的 AVS，服务端部分接口依赖它鉴权）。 */
    fun put(host: String, name: String, value: String) {
        synchronized(lock) {
            val list = cookies.getOrPut(host) { mutableListOf() }
            list.removeAll { it.name == name && it.path == "/" }
            list.add(
                StoredCookie(
                    name = name, value = value, domain = host, path = "/",
                    expiresAt = 0L, secure = true, httpOnly = true, hostOnly = true,
                )
            )
            persist()
        }
    }

    fun has(name: String): Boolean = snapshot().containsKey(name)

    fun clear() {
        synchronized(lock) {
            cookies.clear()
            runCatching { file.delete() }
        }
    }

    private fun Cookie.toStored() = StoredCookie(
        name = name, value = value, domain = domain, path = path,
        expiresAt = expiresAt, secure = secure, httpOnly = httpOnly, hostOnly = hostOnly,
    )

    private fun StoredCookie.toCookie(): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .apply {
            if (hostOnly) hostOnlyDomain(domain) else domain(domain)
        }
        .path(path)
        .apply {
            if (expiresAt > 0) expiresAt(expiresAt)
            if (secure) secure()
            if (httpOnly) httpOnly()
        }
        .build()

    private fun load(): MutableMap<String, MutableList<StoredCookie>> {
        if (!file.isFile) return mutableMapOf()
        return runCatching {
            val map = json.decodeFromString<Map<String, List<StoredCookie>>>(file.readText())
            map.mapValuesTo(mutableMapOf()) { it.value.toMutableList() }
        }.getOrDefault(mutableMapOf())
    }

    private fun persist() {
        runCatching {
            file.writeText(json.encodeToString(cookies.mapValues { it.value.toList() }))
        }
    }
}
