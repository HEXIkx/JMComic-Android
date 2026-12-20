package com.jmcomic.android.data.repo

import com.jmcomic.android.core.net.IpShunt
import com.jmcomic.android.core.net.JmConfigRepository
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** IP 优选：对 API/图片域名并发测速，选出延迟最低且不丢包的 IP，写入设置并持久化结果。 */
class IpShuntManager(
    private val settings: SettingsRepository,
    private val config: JmConfigRepository,
) {

    data class Outcome(
        val apiProbes: List<IpShunt.Probe>,
        val imgProbes: List<IpShunt.Probe>,
        val status: IpShunt.Status,
        val message: String,
    )

    fun status(): IpShunt.Status = IpShunt.statusOf(settings.current())

    fun setEnabled(enabled: Boolean) {
        settings.update { it.copy(ipShuntEnabled = enabled) }
    }

    fun setManual(apiIp: String?, imgIp: String?) {
        settings.update { s ->
            s.copy(
                PreferCDNIP = apiIp?.trim()?.takeIf { IpShunt.isIpv4(it) } ?: s.PreferCDNIP,
                PreferCDNIPImg = imgIp?.trim()?.takeIf { IpShunt.isIpv4(it) } ?: s.PreferCDNIPImg,
                ipShuntEnabled = true,
            )
        }
    }

    fun candidates(domain: String = ""): List<String> =
        IpShunt.candidates(domain, settings.current())

    suspend fun optimize(onProgress: (String) -> Unit = {}): Outcome = withContext(Dispatchers.IO) {
        val s = settings.current()
        val apiDomain = IpShunt.apiDomain(config, s)
        val imgDomain = IpShunt.imgDomain(config, s)
        val apiIps = IpShunt.candidates(apiDomain, s)
        val imgIps = IpShunt.candidates(imgDomain, s)
        if ((apiIps.isEmpty() && imgIps.isEmpty()) || (apiDomain.isBlank() && imgDomain.isBlank())) {
            return@withContext Outcome(emptyList(), emptyList(), status(), "没有可用的测速域名或 IP")
        }
        onProgress("测速 API 分流（${apiDomain.ifBlank { "-" }}）…")
        val apiProbes = IpShunt.probeAll(apiDomain, apiIps, IpShunt.Role.Api)
        onProgress("测速图片分流（${imgDomain.ifBlank { "-" }}）…")
        val imgProbes = IpShunt.probeAll(imgDomain, imgIps, IpShunt.Role.Img)
        val bestApi = pick(apiProbes)
        val bestImg = pick(imgProbes)
        if (bestApi == null && bestImg == null) {
            return@withContext Outcome(apiProbes, imgProbes, status(), "全部 IP 测速失败，已保持原设置")
        }
        // 测速失败的方向必须清空 IP 并回退 DNS，否则坏 IP 会让整个应用 403。
        val status = IpShunt.Status(
            apiIp = bestApi?.ip.orEmpty(),
            apiMs = bestApi?.latencyMs ?: 0L,
            apiLoss = bestApi?.lossPct ?: 100,
            imgIp = bestImg?.ip.orEmpty(),
            imgMs = bestImg?.latencyMs ?: 0L,
            imgLoss = bestImg?.lossPct ?: 100,
        )
        settings.update {
            it.copy(
                ipShuntEnabled = bestApi != null || bestImg != null,
                PreferCDNIP = status.apiIp,
                PreferCDNIPImg = status.imgIp,
                ipShuntResult = IpShunt.encodeStatus(status),
            )
        }
        val message = buildString {
            append("已启用 IP 分流：")
            if (bestApi != null) append("API ${bestApi.ip} ${bestApi.latencyMs}ms")
            if (bestImg != null) {
                if (isNotEmpty()) append("；")
                append("图片 ${bestImg.ip} ${bestImg.latencyMs}ms")
            }
        }
        Outcome(apiProbes.sortedBy { it.latencyMs }, imgProbes.sortedBy { it.latencyMs }, status, message)
    }

    private fun pick(probes: List<IpShunt.Probe>): IpShunt.Probe? =
        probes.filter { it.usable }.minByOrNull { it.latencyMs + it.lossPct * 5L }
}
