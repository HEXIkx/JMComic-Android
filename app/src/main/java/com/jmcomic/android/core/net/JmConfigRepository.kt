package com.jmcomic.android.core.net

import android.content.Context
import com.jmcomic.android.core.parse.textOrNull
import com.jmcomic.android.core.protocol.JmConstants
import com.jmcomic.android.data.settings.AppSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 远端配置（对应桌面 GlobalConfig）。默认值来自内置常量；
 * 从 app*.jpacg.cc/JMComic/config.txt 拉到更高版本时覆盖并持久化。
 */
@Serializable
data class RemoteConfigData(
    val Ver: Int = 92,
    val Url: String = JmConstants.WEB_URL,
    val UrlList: List<String> = JmConstants.WEB_URLS,
    val Url2List: List<String> = JmConstants.API_URLS,
    val PicUrlList: List<String> = JmConstants.IMAGE_URLS,
    val ImgAutoUrl: List<String> = JmConstants.IMG_AUTO_HOSTS,
    val CdnApiUrl: String = JmConstants.CDN_API_URL,
    val CdnImgUrl: String = JmConstants.CDN_IMG_URL,
    val ProxyApiUrl: String = JmConstants.PROXY_API_URL,
    val ProxyImgUrl: String = JmConstants.PROXY_IMG_URL,
    val ProxyApiDomain: String = JmConstants.PROXY_API_DOMAIN,
    val ProxyImgDomain: String = JmConstants.PROXY_IMG_DOMAIN,
    val HeaderVer: String = JmConstants.HEADER_VER,
    val JMServerUrl: String = JmConstants.JM_SERVER_URL,
    val DohUrlList: List<String> = JmConstants.DOH_URLS,
    val EchDomain: String = JmConstants.ECH_DOMAIN,
    val OtherCloudflareDomain: List<String> = JmConstants.OTHER_CF_HOSTS,
    val updateAt: Long = 0L,
)

data class BaseUrl(val base: String, val label: String)

class JmConfigRepository(context: Context) {

    private val file = File(context.filesDir, "remote_config.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Volatile
    private var data: RemoteConfigData = load()

    fun current(): RemoteConfigData = data

    val headerVer: String get() = data.HeaderVer

    fun apiBase(settings: AppSettings): BaseUrl = when (val index = settings.ProxySelectIndex) {
        5 -> BaseUrl(data.CdnApiUrl, "CDN")
        6 -> BaseUrl("https://${data.ProxyApiDomain}/${apiInnerHost(settings)}", "US反代")
        7 -> BaseUrl(apiInnerHost(settings), "自定义域名")
        else -> {
            val url = data.Url2List.getOrNull((index - 1).coerceAtLeast(0))
                ?: data.Url2List.firstOrNull() ?: JmConstants.API_URLS[0]
            BaseUrl(url, "分流${index.coerceIn(1, 4)}")
        }
    }

    fun imageBase(settings: AppSettings): BaseUrl = when (val index = settings.ProxyImgSelectIndex) {
        5 -> BaseUrl(data.CdnImgUrl, "CDN")
        6 -> BaseUrl("https://${data.ProxyImgDomain}/${imgInnerHost(settings)}", "US反代")
        7 -> BaseUrl(imgInnerHost(settings), "自定义域名")
        else -> {
            val url = data.PicUrlList.getOrNull((index - 1).coerceAtLeast(0))
                ?: data.PicUrlList.firstOrNull() ?: JmConstants.IMAGE_URLS[0]
            BaseUrl(url, "分流${index.coerceIn(1, 4)}")
        }
    }

    /** API 重试候选：当前线路优先，再依次尝试其余 API 域名。 */
    fun apiCandidates(settings: AppSettings): List<BaseUrl> {
        val primary = apiBase(settings)
        val list = mutableListOf(primary)
        if (settings.ProxySelectIndex == 6) {
            data.Url2List.forEach { url ->
                val host = hostOf(url)
                val base = "https://${data.ProxyApiDomain}/$host"
                if (list.none { it.base == base }) list.add(BaseUrl(base, "US反代"))
            }
            return list
        }
        data.Url2List.forEach { url ->
            if (list.none { it.base.equals(url, true) }) list.add(BaseUrl(url, "备用"))
        }
        return list
    }

    /** 图片重试候选：当前线路优先，再依次尝试其余 CDN 域名（与桌面兜底逻辑一致）。 */
    fun imageCandidates(settings: AppSettings): List<BaseUrl> {
        val primary = imageBase(settings)
        val list = mutableListOf(primary)
        for (url in data.PicUrlList) {
            if (list.none { it.base.equals(url, true) }) list.add(BaseUrl(url, "CDN"))
        }
        for (host in data.ImgAutoUrl) {
            val url = if (host.startsWith("http")) host else "https://$host"
            if (list.none { it.base.equals(url, true) }) list.add(BaseUrl(url, "自动CDN"))
        }
        for (ip in settings.PreferCDNIPImg.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
            val host = hostOf(primary.base)
            if (host.isNotBlank()) {
                val base = primary.base.replace(host, ip)
                if (list.none { it.base == base }) list.add(BaseUrl(base, "优选IP"))
            }
        }
        return list
    }

    fun webBase(settings: AppSettings): BaseUrl {
        val index = settings.RegisterProsyIndex.coerceIn(1, data.UrlList.size.coerceAtLeast(1)) - 1
        return BaseUrl(data.UrlList.getOrElse(index) { data.UrlList.firstOrNull() ?: data.Url }, "注册分流")
    }

    fun webCandidates(settings: AppSettings): List<BaseUrl> {
        val primary = webBase(settings)
        return buildList {
            add(primary)
            data.UrlList.forEach { if (it != primary.base) add(BaseUrl(it, "备用")) }
        }
    }

    fun parseRemoteConfig(text: String): Boolean {
        val kv = mutableMapOf<String, String>()
        text.replace("\r", "").split("\n").forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || !trimmed.contains('=')) return@forEach
            val key = trimmed.substringBefore('=').trim()
            val value = trimmed.substringAfter('=').trim()
            if (key.isNotEmpty()) kv[key] = value
        }
        val ver = kv["Ver"]?.toIntOrNull() ?: 0
        if (ver <= data.Ver && data.updateAt > 0) return false
        val old = data
        data = old.copy(
            Ver = ver.takeIf { it > 0 } ?: old.Ver,
            Url = kv["Url"]?.takeIf { it.isNotBlank() } ?: old.Url,
            UrlList = kv["UrlList"]?.splitToUrls() ?: old.UrlList,
            Url2List = kv["Url2List"]?.splitToUrls() ?: old.Url2List,
            PicUrlList = kv["PicUrlList"]?.splitToUrls() ?: old.PicUrlList,
            ImgAutoUrl = kv["ImgAutoUrl"]?.splitToHosts() ?: old.ImgAutoUrl,
            CdnApiUrl = kv["CdnApiUrl"] ?: old.CdnApiUrl,
            CdnImgUrl = kv["CdnImgUrl"] ?: old.CdnImgUrl,
            ProxyApiUrl = kv["ProxyApiUrl"] ?: old.ProxyApiUrl,
            ProxyImgUrl = kv["ProxyImgUrl"] ?: old.ProxyImgUrl,
            ProxyApiDomain = kv["ProxyApiDomain2"] ?: old.ProxyApiDomain,
            ProxyImgDomain = kv["ProxyImgDomain2"] ?: old.ProxyImgDomain,
            HeaderVer = kv["HeaderVer"] ?: old.HeaderVer,
            JMServerUrl = kv["JMServerUrl"] ?: old.JMServerUrl,
            DohUrlList = kv["DohUrlList"]?.splitToUrls() ?: old.DohUrlList,
            EchDomain = kv["EchDomain"] ?: old.EchDomain,
            OtherCloudflareDomain = kv["OtherCloudflareDomain"]?.splitToHosts() ?: old.OtherCloudflareDomain,
            updateAt = System.currentTimeMillis(),
        )
        persist()
        return true
    }

    fun updateFromServerInfo(apiBase: String, settings: AppSettings) {
        // 目前仅占位：域名服务器更新需要额外协议，保留接口供后续接入。
    }

    fun labelOf(settings: AppSettings): Pair<String, String> =
        apiBase(settings).label to imageBase(settings).label

    private fun apiInnerHost(settings: AppSettings): String {
        if (settings.ProxySelectIndex == 7 && settings.HostApiDomain.isNotBlank()) {
            val host = settings.HostApiDomain.trim()
            return if (host.startsWith("http")) host else "https://$host"
        }
        return data.ProxyApiUrl
    }

    private fun imgInnerHost(settings: AppSettings): String {
        if (settings.ProxyImgSelectIndex == 7 && settings.HostImgDomain.isNotBlank()) {
            val host = settings.HostImgDomain.trim()
            return if (host.startsWith("http")) host else "https://$host"
        }
        return data.ProxyImgUrl
    }

    private fun hostOf(url: String): String = runCatching {
        val withoutScheme = url.substringAfter("://", url)
        withoutScheme.substringBefore('/')
    }.getOrDefault("")

    private fun persist() {
        runCatching { file.writeText(json.encodeToString(data)) }
    }

    private fun load(): RemoteConfigData {
        if (!file.isFile) return RemoteConfigData()
        return runCatching {
            json.decodeFromString<RemoteConfigData>(file.readText())
        }.getOrDefault(RemoteConfigData())
    }

    private fun String.splitToUrls(): List<String> =
        split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun String.splitToHosts(): List<String> =
        split(',').map { it.trim().removePrefix("https://").removePrefix("http://").trimEnd('/') }
            .filter { it.isNotEmpty() }
}
