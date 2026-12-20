package com.jmcomic.android.core.net

import com.jmcomic.android.core.protocol.JmCrypto
import com.jmcomic.android.core.protocol.JmConstants
import com.jmcomic.android.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * IP 分流：把 API / 图片域名的 DNS 结果固定到测速选出的 CDN IP。
 * 保持 URL 主机名不变（只替换 DNS 解析），因此 TLS SNI/证书校验仍然正确。
 */
object IpShunt {

    data class Probe(
        val ip: String,
        val latencyMs: Long,
        val lossPct: Int,
        val role: Role,
    ) {
        val usable: Boolean get() = latencyMs > 0 && lossPct < 100
    }

    enum class Role(val label: String) { Api("API"), Img("图片") }

    data class Status(
        val apiIp: String = "",
        val apiMs: Long = 0,
        val apiLoss: Int = 100,
        val imgIp: String = "",
        val imgMs: Long = 0,
        val imgLoss: Int = 100,
    )

    private val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun isIpv4(value: String): Boolean = ipv4.matches(value.trim())

    fun apiDomain(config: JmConfigRepository, settings: AppSettings): String =
        domainOf(config.apiBase(settings).base)

    fun imgDomain(config: JmConfigRepository, settings: AppSettings): String =
        domainOf(config.imageBase(settings).base)

    private fun domainOf(base: String): String = runCatching {
        URI(base).host.orEmpty()
    }.getOrDefault("").takeIf { it.isNotBlank() && !isIpv4(it) }.orEmpty()

    /**
     * 候选 IP 必须来自目标域名自身的解析结果，否则把域名指到无关 CDN IP
     * 会因 SNI/源站不匹配被源站返回 403（实测 Cloudflare IP + 非 CF 域名）。
     */
    fun candidates(domain: String, settings: AppSettings): List<String> {
        val list = linkedSetOf<String>()
        if (domain.isNotBlank()) {
            runCatching {
                Dns.SYSTEM.lookup(domain)
                    .mapNotNull { it.hostAddress }
                    .filter { isIpv4(it) }
                    .forEach { list.add(it) }
            }
        }
        settings.PreferCDNList.split(',').map { it.trim() }.filter { isIpv4(it) }.forEach { list.add(it) }
        if (list.isEmpty()) {
            JmConstants.BEST_CF_IPS.take(8).forEach { list.add(it) }
            JmConstants.PROXY_IPS.take(8).forEach { list.add(it) }
        }
        return list.toList().take(20)
    }

    /** 并发测速；latency 为成功请求的中位/平均耗时，loss 为失败比例。 */
    suspend fun probeAll(
        domain: String,
        ips: List<String>,
        role: Role,
        attempts: Int = 2,
    ): List<Probe> = coroutineScope {
        if (domain.isBlank()) return@coroutineScope emptyList()
        ips.map { ip -> async(Dispatchers.IO) { probe(domain, ip, role, attempts) } }.awaitAll()
    }

    private fun probe(domain: String, ip: String, role: Role, attempts: Int): Probe {
        val dns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(InetAddress.getByName(ip))
        }
        val client = OkHttpClient.Builder()
            .dns(dns)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
        var ok = 0
        var total = 0L
        repeat(attempts) {
            val started = System.nanoTime()
            val success = runCatching {
                val builder = if (role == Role.Api) {
                    val ts = System.currentTimeMillis() / 1000
                    Request.Builder()
                        .url("https://$domain/latest/?page=0&lang=CN")
                        .header("token", JmCrypto.token(ts))
                        .header("tokenparam", JmCrypto.tokenParam(ts))
                        .header("version", JmConstants.APP_VERSION)
                        .header("user-agent", JmConstants.UA_CONTENT)
                } else {
                    Request.Builder()
                        .url("https://$domain/media/albums/1447694_3x4.jpg")
                        .header("user-agent", JmConstants.UA_CONTENT)
                        .header("accept", "image/*,*/*;q=0.8")
                }
                client.newCall(builder.get().build()).execute().use { response ->
                    if (role == Role.Api) response.code == 200
                    else response.code in 200..299
                }
            }.getOrDefault(false)
            val cost = (System.nanoTime() - started) / 1_000_000
            if (success) {
                ok++
                total += cost
            }
        }
        val latency = if (ok > 0) total / ok else 0L
        val loss = (attempts - ok) * 100 / attempts.coerceAtLeast(1)
        return Probe(ip = ip, latencyMs = latency, lossPct = loss, role = role)
    }

    /** 给 OkHttp 用的 DNS：只固定当前使用的 API/图片域名，其余域名走原解析器。 */
    fun dnsFor(
        settings: AppSettings,
        config: JmConfigRepository,
        fallback: Dns?,
    ): Dns? {
        if (!settings.ipShuntEnabled) return fallback
        val map = mutableMapOf<String, String>()
        val apiDomain = apiDomain(config, settings)
        val imgDomain = imgDomain(config, settings)
        if (apiDomain.isNotBlank() && isIpv4(settings.PreferCDNIP)) map[apiDomain] = settings.PreferCDNIP.trim()
        if (imgDomain.isNotBlank() && isIpv4(settings.PreferCDNIPImg)) map[imgDomain] = settings.PreferCDNIPImg.trim()
        if (map.isEmpty()) return fallback
        return object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val ip = map[hostname]
                return if (ip != null) listOf(InetAddress.getByName(ip))
                else (fallback?.lookup(hostname) ?: Dns.SYSTEM.lookup(hostname))
            }
        }
    }

    fun statusOf(settings: AppSettings): Status = parseStatus(settings.ipShuntResult)

    fun encodeStatus(status: Status): String =
        "api=${status.apiIp}|${status.apiMs}|${status.apiLoss};img=${status.imgIp}|${status.imgMs}|${status.imgLoss}"

    fun parseStatus(raw: String): Status {
        if (raw.isBlank()) return Status()
        return runCatching {
            val api = raw.substringAfter("api=", "").substringBefore(';').split('|')
            val img = raw.substringAfter("img=", "").substringBefore(';').split('|')
            Status(
                apiIp = api.getOrElse(0) { "" },
                apiMs = api.getOrElse(1) { "0" }.toLongOrNull() ?: 0L,
                apiLoss = api.getOrElse(2) { "100" }.toIntOrNull() ?: 100,
                imgIp = img.getOrElse(0) { "" },
                imgMs = img.getOrElse(1) { "0" }.toLongOrNull() ?: 0L,
                imgLoss = img.getOrElse(2) { "100" }.toIntOrNull() ?: 100,
            )
        }.getOrDefault(Status())
    }
}
