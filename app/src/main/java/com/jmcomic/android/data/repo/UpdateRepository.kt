package com.jmcomic.android.data.repo

import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmApiSpec
import com.jmcomic.android.core.protocol.JmConstants
import com.jmcomic.android.core.net.JmConfigRepository
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppUpdateInfo(
    val newVersion: String,
    val changelog: String,
    val downloadUrl: String,
)

/** 检查更新与远端配置更新；不执行静默安装。 */
class UpdateRepository(
    private val api: JmApiClient,
    private val settings: SettingsRepository,
    private val config: JmConfigRepository,
) {

    fun currentVersion(): String = JmConstants.APP_VERSION

    suspend fun checkAppUpdate(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val isPre = settings.current().IsPreUpdate != 0
        val file = if (isPre) "version_pre.txt" else "version.txt"
        val params = mapOf(
            "version" to JmConstants.APP_VERSION,
            "platform" to "Android",
        )
        for (host in JmConstants.UPDATE_HOSTS) {
            val text = runCatching {
                api.plainText(host + "/" + file + "?" + params.entries.joinToString("&") {
                    "${it.key}=${it.value}"
                })
            }.getOrNull() ?: continue
            val version = text.trim().lineSequence().firstOrNull()?.trim().orEmpty()
            if (version.isBlank()) continue
            if (!isNewer(version, JmConstants.APP_VERSION)) return@withContext null
            val changelog = runCatching {
                api.plainText(
                    host + "/" + version + ".txt?" + params.entries.joinToString("&") {
                        "${it.key}=${it.value}"
                    }
                )
            }.getOrDefault("")
            return@withContext AppUpdateInfo(
                newVersion = version,
                changelog = changelog,
                downloadUrl = "https://github.com/tonquer/JMComic-qt/releases",
            )
        }
        null
    }

    suspend fun updateRemoteConfig(): Boolean = withContext(Dispatchers.IO) {
        for (host in JmConstants.UPDATE_HOSTS) {
            val text = runCatching {
                api.plainText(host + "/config.txt?version=" + JmConstants.APP_VERSION)
            }.getOrNull() ?: continue
            if (text.isBlank()) continue
            if (config.parseRemoteConfig(text)) return@withContext true
        }
        false
    }

    fun remoteConfigVersion(): Int = config.current().Ver

    private fun isNewer(candidate: String, current: String): Boolean {
        val a = versionNumbers(candidate)
        val b = versionNumbers(current)
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun versionNumbers(raw: String): List<Int> =
        raw.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '_')
            .mapNotNull { regexNumber(it) }

    private fun regexNumber(part: String): Int? =
        Regex("\\d+").find(part)?.value?.toIntOrNull()
}
