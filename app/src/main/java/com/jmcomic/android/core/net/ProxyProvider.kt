package com.jmcomic.android.core.net

import com.jmcomic.android.data.settings.AppSettings
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket

/** 按设置构建代理。类型：0 无 / 1 HTTP / 2 Sock5 / 3 系统。 */
private class ProxyAuth(private val user: String, private val password: String) : Authenticator {
    override fun authenticate(route: okhttp3.Route?, response: okhttp3.Response): okhttp3.Request? {
        val credential = Credentials.basic(user, password)
        if (response.request.header("Proxy-Authorization") == credential) return null
        return response.request.newBuilder()
            .header("Proxy-Authorization", credential)
            .build()
    }
}

object ProxyProvider {

    class Resolved(val proxy: Proxy?, val authenticator: Authenticator?)

    fun resolve(settings: AppSettings): Resolved {
        val proxy = when (settings.IsHttpProxy) {
            1 -> parseProxy(settings.HttpProxy, Proxy.Type.HTTP)
            2 -> parseProxy(settings.Sock5Proxy, Proxy.Type.SOCKS)
            else -> null
        } ?: return Resolved(null, null)

        val credentials = credentialOf(
            if (settings.IsHttpProxy == 1) settings.HttpProxy else settings.Sock5Proxy
        )
        val authenticator = if (credentials != null && settings.IsHttpProxy == 1) {
            ProxyAuth(credentials.first, credentials.second)
        } else {
            null
        }
        return Resolved(proxy, authenticator)
    }

    fun apply(builder: OkHttpClient.Builder, settings: AppSettings): OkHttpClient.Builder {
        if (settings.IsHttpProxy == 3) {
            // 系统代理：交给默认 ProxySelector，不显式设置 proxy。
            return builder
        }
        val resolved = resolve(settings)
        if (resolved.proxy != null) {
            builder.proxy(resolved.proxy)
            if (resolved.authenticator != null) {
                builder.proxyAuthenticator(resolved.authenticator)
            }
        }
        return builder
    }

    fun proxyLabel(settings: AppSettings): String = when (settings.IsHttpProxy) {
        1 -> settings.HttpProxy
        2 -> settings.Sock5Proxy
        3 -> "系统代理"
        else -> "无代理"
    }.ifBlank { "未配置" }

    private fun parseProxy(raw: String, type: Proxy.Type): Proxy? {
        if (raw.isBlank() || type != Proxy.Type.HTTP && type != Proxy.Type.SOCKS) return null
        var text = raw.trim()
        val scheme = when {
            text.startsWith("socks5h://", true) -> "socks5h://"
            text.startsWith("socks5://", true) -> "socks5://"
            text.startsWith("sock5://", true) -> "sock5://"
            text.startsWith("http://", true) -> "http://"
            text.startsWith("https://", true) -> "https://"
            else -> ""
        }
        if (scheme.isNotEmpty()) text = text.substring(scheme.length)
        val slash = text.indexOf('/')
        if (slash >= 0) text = text.substring(0, slash)
        val at = text.lastIndexOf('@')
        if (at >= 0) text = text.substring(at + 1)
        val hostPort = text.split(':')
        if (hostPort.size != 2) return null
        val host = hostPort[0].trim()
        val port = hostPort[1].trim().toIntOrNull() ?: return null
        if (host.isEmpty()) return null
        return try {
            Proxy(type, InetSocketAddress(host, port))
        } catch (_: Exception) {
            null
        }
    }

    private fun credentialOf(raw: String): Pair<String, String>? {
        val match = Regex("://([^/@:]+):([^/@]+)@").find(raw) ?: return null
        return match.groupValues[1] to match.groupValues[2]
    }

    // 仅用于测试连接：直接建 TCP 连接，判断代理端口是否可达。
    fun canConnect(host: String, port: Int, timeoutMs: Int = 3000): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
        }
        true
    } catch (_: Exception) {
        false
    }
}
