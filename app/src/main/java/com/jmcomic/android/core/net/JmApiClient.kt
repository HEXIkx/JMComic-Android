package com.jmcomic.android.core.net

import com.jmcomic.android.core.parse.textOrNull
import com.jmcomic.android.core.protocol.JmConstants
import com.jmcomic.android.core.protocol.JmCrypto
import com.jmcomic.android.core.protocol.JmException
import com.jmcomic.android.data.settings.AppSettings
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

enum class JmMethod { GET, POST }

data class JmApiSpec(
    val path: String,
    val params: Map<String, String> = emptyMap(),
    val method: JmMethod = JmMethod.GET,
    val contentToken: Boolean = false,
    val withAuth: Boolean = true,
    val web: Boolean = false,
    val referer: String = "",
    val timeoutSeconds: Int = 0,
    val extraHeaders: Map<String, String> = emptyMap(),
    val candidateOverride: List<BaseUrl>? = null,
)

data class JmResult(
    val code: Int,
    val message: String,
    val data: JsonElement,
    val finalUrl: String,
    val rawText: String,
)

/**
 * 禁漫 HTTP 客户端。职责：
 * - 按设置/远端配置选择 API/图片/网页域名，失败自动换线；
 * - 计算 token/tokenparam、附加 Bearer；
 * - 解析 JSON 包络并解密 data；
 * - 图片下载（含空图检测/破缓存重试/多 CDN 回退）。
 */
class JmApiClient(
    private val settingsRepo: SettingsRepository,
    private val config: JmConfigRepository,
    private val session: SessionStore,
    private val cookieJar: JmCookieJar,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /**
     * 当前带登录态的请求收到服务端“请先登录”响应时调用；参数是该请求实际使用的 token。
     * 返回 true 表示已通过保存的账号密码静默重登，调用方会用新 token 重试一次原请求；
     * 返回 false 表示无法恢复（本地登录态已被清理），原请求按 LoginRequired 失败。
     */
    @Volatile
    var authRecovery: (suspend (String) -> Boolean)? = null

    private class Clients(
        val api: OkHttpClient,
        val image: OkHttpClient,
        val plain: OkHttpClient,
    )

    @Volatile
    private var cached: Clients? = null

    @Volatile
    private var cachedFingerprint: String = ""

    private fun settings(): AppSettings = settingsRepo.current()

    private fun apiTimeoutSeconds(): Int {
        val idx = settings().ApiTimeOut.coerceIn(0, JmConstants.API_TIMEOUTS.lastIndex)
        return JmConstants.API_TIMEOUTS[idx]
    }

    private fun imgTimeoutSeconds(): Int {
        val idx = settings().ImgTimeOut.coerceIn(0, JmConstants.IMG_TIMEOUTS.lastIndex)
        return JmConstants.IMG_TIMEOUTS[idx]
    }

    private fun fingerprint(): String = listOf(
        settings().IsHttpProxy,
        settings().HttpProxy,
        settings().Sock5Proxy,
        settings().EnableDoh,
        settings().DohAddress,
        settings().ApiTimeOut,
        settings().ImgTimeOut,
        settings().UerAgent,
        settings().ipShuntEnabled,
        settings().PreferCDNIP,
        settings().PreferCDNIPImg,
        settings().PreferCDNIPImg,
    ).joinToString("|")

    private fun clients(): Clients {
        val fp = fingerprint()
        cached?.let { if (fp == cachedFingerprint) return it }
        synchronized(this) {
            cached?.let { if (fp == cachedFingerprint) return it }
            val s = settings()
            val bootstrap = OkHttpClient.Builder()
                .cookieJar(cookieJar)
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(6, TimeUnit.SECONDS)
                .build()
            val doh = DohDns(settingsRepo) { bootstrap }
            val apiBuilder = OkHttpClient.Builder()
                .cookieJar(cookieJar)
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(apiTimeoutSeconds().toLong(), TimeUnit.SECONDS)
                .readTimeout(apiTimeoutSeconds().toLong(), TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
            val baseDns = if (s.EnableDoh != 0) doh else null
            val shuntDns = IpShunt.dnsFor(s, config, baseDns)
            if (shuntDns != null) apiBuilder.dns(shuntDns)
            ProxyProvider.apply(apiBuilder, s)
            val api = apiBuilder.build()
            val imageBuilder = api.newBuilder()
                .connectTimeout(imgTimeoutSeconds().toLong(), TimeUnit.SECONDS)
                .readTimeout(imgTimeoutSeconds().toLong(), TimeUnit.SECONDS)
            val built = Clients(
                api = api,
                image = imageBuilder.build(),
                plain = OkHttpClient.Builder()
                    .cookieJar(cookieJar)
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .apply { ProxyProvider.apply(this, s) }
                    .build(),
            )
            cached = built
            cachedFingerprint = fp
            return built
        }
    }

    /** API 登录响应中的 AVS 需要落到登录域名的 Cookie 上，部分会员接口（金币商店等）依赖它。 */
    fun saveCookieForApi(name: String, value: String) {
        val base = runCatching { config.apiBase(settings()) }.getOrNull() ?: return
        val host = runCatching { base.base.toHttpUrlOrNull()?.host }.getOrNull() ?: return
        cookieJar.put(host, name, value)
    }

    fun hasCookie(name: String): Boolean = cookieJar.has(name)

    // ------------------------------------------------------------------
    // 公共 API
    // ------------------------------------------------------------------

    suspend fun data(spec: JmApiSpec): JsonElement = execute(spec).data

    suspend fun obj(spec: JmApiSpec): JsonObject =
        (execute(spec).data as? JsonObject) ?: JsonObject(emptyMap())

    suspend fun array(spec: JmApiSpec): JsonArray =
        (execute(spec).data as? JsonArray) ?: JsonArray(emptyList())

    suspend fun message(spec: JmApiSpec): String {
        val result = execute(spec)
        val data = result.data
        return if (data is JsonObject) {
            data.textOrNull("msg") ?: data.textOrNull("message") ?: result.message
        } else {
            result.message
        }
    }

    suspend fun statusMessage(spec: JmApiSpec): Pair<Boolean, String> {
        val result = execute(spec)
        val data = result.data
        if (data is JsonObject) {
            val status = (data.textOrNull("status") ?: "").lowercase()
            val msg = data.textOrNull("msg") ?: data.textOrNull("message") ?: result.message
            return (status == "ok") to msg
        }
        return false to result.message
    }

    /** 原始文本请求（HTML 表单流程 / 验证码 / version.txt）。 */
    suspend fun rawText(spec: JmApiSpec): String = execute(spec).rawText

    suspend fun plainText(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            clients().plain.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw JmException.Http(response.code)
                response.body?.string() ?: ""
            }
        }

    /** 网页类二进制资源（注册验证码图片）。 */
    suspend fun fetchWebBinary(path: String): ByteArray = withContext(Dispatchers.IO) {
        val bases = config.webCandidates(settings())
        var lastError: JmException? = null
        for (base in bases) {
            val url = base.base.trimEnd('/') + path
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("user-agent", JmConstants.UA_WEB)
                    .header("accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    .header("Referer", base.base.trimEnd('/') + "/signup")
                    .get()
                    .build()
                clients().plain.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw JmException.Http(response.code)
                    return@withContext response.body?.bytes() ?: ByteArray(0)
                }
            } catch (e: JmException) {
                lastError = e
            } catch (e: java.io.IOException) {
                lastError = JmException.Network(e)
            }
        }
        throw lastError ?: JmException.Network()
    }

    // ------------------------------------------------------------------
    // 请求执行
    // ------------------------------------------------------------------

    suspend fun execute(spec: JmApiSpec): JmResult = withContext(Dispatchers.IO) {
        val candidates = when {
            spec.candidateOverride != null -> spec.candidateOverride
            spec.web -> config.webCandidates(settings())
            else -> config.apiCandidates(settings())
        }.ifEmpty { listOf(config.apiBase(settings())) }

        var lastError: JmException? = null
        val maxAttempts = candidates.size.coerceAtMost(4)
        var authRetried = false
        var i = 0
        while (i < maxAttempts) {
            val base = candidates[i]
            val tokenUsed = session.token
            try {
                return@withContext executeOnce(base, spec)
            } catch (e: JmException) {
                lastError = e
                if (e is JmException.LoginRequired) {
                    val recovery = authRecovery
                    if (spec.withAuth && tokenUsed.isNotBlank() && !authRetried && recovery != null) {
                        authRetried = true
                        val recovered = runCatching { recovery.invoke(tokenUsed) }.getOrDefault(false)
                        if (recovered && session.token.isNotBlank()) {
                            i = 0
                            continue
                        }
                    }
                    throw e
                }
                if (!isRetryable(e)) throw e
                i++
            }
        }
        throw lastError ?: JmException.Network()
    }

    private fun isRetryable(e: JmException): Boolean = when (e) {
        is JmException.Network, is JmException.Timeout, is JmException.Dns,
        is JmException.Tls, is JmException.Proxy, is JmException.Cloudflare,
        is JmException.Parse -> true
        is JmException.Http -> e.statusCode >= 500 || e.statusCode == 429
        else -> false
    }

    private fun executeOnce(base: BaseUrl, spec: JmApiSpec): JmResult {
        val ts = System.currentTimeMillis() / 1000L
        val url = buildUrl(base.base, spec.path, spec.params)
        val headers = buildHeaders(ts, spec)
        val requestBuilder = Request.Builder().url(url).headers(headers)
        if (spec.method == JmMethod.POST) {
            val form = FormBody.Builder()
            spec.params.forEach { (k, v) -> form.add(k, v) }
            requestBuilder.post(form.build())
        } else {
            requestBuilder.get()
        }
        val client = clients().api
        val call = client.newCall(requestBuilder.build())
        if (spec.timeoutSeconds > 0) {
            call.timeout().timeout(spec.timeoutSeconds.toLong(), TimeUnit.SECONDS)
        }
        val response = try {
            call.execute()
        } catch (e: SocketTimeoutException) {
            throw JmException.Timeout(e)
        } catch (e: UnknownHostException) {
            throw JmException.Dns(e)
        } catch (e: SSLException) {
            throw JmException.Tls(e)
        } catch (e: java.net.ConnectException) {
            throw if (settings().IsHttpProxy != 0) JmException.Proxy(e) else JmException.Network(e)
        } catch (e: java.io.IOException) {
            throw if (settings().IsHttpProxy != 0) JmException.Proxy(e) else JmException.Network(e)
        }

        response.use { resp ->
            val bodyText = runCatching { resp.body?.string() ?: "" }.getOrDefault("")
            val finalUrl = resp.request.url.toString()
            if (!resp.isSuccessful) {
                if (isCloudflare(resp.code, bodyText)) throw JmException.Cloudflare(bodyText.take(300))
                if (resp.code == 401) throw JmException.LoginRequired(bodyText.take(200))
                throw JmException.Http(resp.code, bodyText.take(500))
            }
            // 网页/HTML 类请求：不解密，直接返回文本
            if (spec.web || spec.contentToken) {
                if (isCloudflare(resp.code, bodyText)) throw JmException.Cloudflare(bodyText.take(300))
                return JmResult(resp.code, "", JsonNull, finalUrl, bodyText)
            }
            return parseEnvelope(bodyText, ts, finalUrl)
        }
    }

    private fun buildHeaders(ts: Long, spec: JmApiSpec): Headers {
        val b = Headers.Builder()
        val s = settings()
        if (spec.web) {
            b.set("user-agent", JmConstants.UA_WEB)
            b.set("accept-language", "zh-CN,zh;q=0.9")
            b.set("accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8")
            if (spec.method == JmMethod.POST) b.set("Content-Type", "application/x-www-form-urlencoded")
            if (spec.referer.isNotBlank()) b.set("Referer", spec.referer)
        } else {
            val secret = if (spec.contentToken) JmConstants.TOKEN_SECRET_2 else JmConstants.TOKEN_SECRET
            b.set("tokenparam", JmCrypto.tokenParam(ts, config.headerVer))
            b.set("token", JmCrypto.token(ts, secret))
            b.set("version", JmConstants.APP_VERSION)
            if (spec.contentToken) {
                b.set("user-agent", JmConstants.UA_CONTENT)
            } else if (s.UerAgent.isNotBlank()) {
                b.set("user-agent", s.UerAgent)
            }
            if (spec.method == JmMethod.POST) b.set("Content-Type", "application/x-www-form-urlencoded")
            if (spec.withAuth) {
                session.token.takeIf { it.isNotBlank() }?.let { b.set("authorization", "Bearer $it") }
            }
        }
        spec.extraHeaders.forEach { (k, v) -> b.set(k, v) }
        return b.build()
    }

    private fun parseEnvelope(text: String, ts: Long, finalUrl: String): JmResult {
        val trimmed = text.trim().trimStart('\uFEFF')
        if (trimmed.isEmpty()) throw JmException.Parse("empty response")
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrElse {
            throw JmException.Parse("json decode failed: ${trimmed.take(160)}", it)
        }
        val obj = root as? JsonObject ?: return JmResult(200, "", root, finalUrl, trimmed)
        val code = obj["code"].let {
            when (it) {
                is JsonPrimitive -> it.content.toIntOrNull() ?: 0
                else -> 0
            }
        }
        val message = obj.textOrNull("message") ?: ""
        val errorMsg = obj.textOrNull("errorMsg") ?: ""
        if (code != 200) {
            if (errorMsg.contains("under review", true)) throw JmException.UnderReview()
            val msg = message.ifBlank { errorMsg }
            if (isLoginRequiredMessage(msg)) throw JmException.LoginRequired(msg)
            throw JmException.Api(code, msg)
        }
        val dataEl = obj["data"]
        val data: JsonElement = when {
            dataEl == null || dataEl is JsonNull -> JsonNull
            dataEl is JsonPrimitive && dataEl.isString -> {
                val encoded = dataEl.content
                if (encoded.isBlank()) {
                    JsonNull
                } else {
                    val decrypted = JmCrypto.tryDecrypt(encoded, ts)
                    if (decrypted != null) {
                        runCatching { json.parseToJsonElement(decrypted) }
                            .getOrElse { throw JmException.Parse("decrypted json invalid") }
                    } else if (encoded.trimStart().startsWith("{") || encoded.trimStart().startsWith("[")) {
                        runCatching { json.parseToJsonElement(encoded) }
                            .getOrElse { throw JmException.Parse("plain json invalid") }
                    } else {
                        throw JmException.Parse("decrypt failed")
                    }
                }
            }
            else -> dataEl
        }
        return JmResult(code, message, data, finalUrl, trimmed)
    }

    private fun isLoginRequiredMessage(msg: String): Boolean {
        val text = msg.trim()
        if (text.isEmpty()) return false
        return text.contains("請先登入") || text.contains("请先登录") ||
            text.contains("請登入") || text.contains("请登录") ||
            text.contains("未登入") || text.contains("未登录") ||
            text.contains("登录已过期") || text.contains("登入已過期") ||
            text.contains("login required", true) ||
            text.contains("not logged in", true) ||
            text.contains("token expired", true)
    }

    private fun isCloudflare(code: Int, body: String): Boolean {
        if (code == 403 || code == 503) {
            return body.contains("Just a moment", true) ||
                body.contains("Edge IP Restricted", true) ||
                body.contains("Sorry, you have been blocked", true) ||
                body.contains("cf-chl", true)
        }
        return false
    }

    // ------------------------------------------------------------------
    // URL 构建
    // ------------------------------------------------------------------

    private fun buildUrl(base: String, path: String, params: Map<String, String>): String {
        if (path.startsWith("http://") || path.startsWith("https://")) {
            if (params.isEmpty()) return path
            val separator = if ('?' in path) '&' else '?'
            return path + separator + encodeQuery(params)
        }
        val cleanBase = base.trimEnd('/')
        return when {
            path.isEmpty() -> cleanBase + if (params.isEmpty()) "" else "/?" + encodeQuery(params)
            path.endsWith("?") -> cleanBase + path + encodeQuery(params)
            params.isNotEmpty() -> cleanBase + path + "/?" + encodeQuery(params)
            else -> cleanBase + path
        }
    }

    private fun encodeQuery(params: Map<String, String>): String = params.entries.joinToString("&") { (k, v) ->
        "${urlEncode(k)}=${urlEncode(v)}"
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    // ------------------------------------------------------------------
    // 图片下载
    // ------------------------------------------------------------------

    /**
     * 下载图片。pathOrUrl 可以是相对路径（/media/photos/...），也可是完整 URL。
     * 返回原始字节；空图/404 会自动换 CDN 或带缓存参数重试。
     */
    suspend fun fetchImage(
        pathOrUrl: String,
        referer: String = "",
        onProgress: ((Long, Long) -> Unit)? = null,
    ): ByteArray = withContext(Dispatchers.IO) {
        val candidates = if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
            listOf(BaseUrl("", "direct"))
        } else {
            config.imageCandidates(settings())
        }
        var lastError: JmException? = null
        for (candidate in candidates) {
            val fullUrl = if (candidate.base.isEmpty()) {
                pathOrUrl
            } else {
                candidate.base.trimEnd('/') + pathOrUrl
            }
            val urls = mutableListOf(fullUrl)
            if (JmConstants.THUMB_SUFFIX in fullUrl) {
                urls.add(fullUrl.replace(JmConstants.THUMB_SUFFIX, ""))
            }
            for (url in urls) {
                try {
                    var bytes = fetchBytes(url, referer, onProgress)
                    if (bytes.size < 20) {
                        val bust = if ('?' in url) "&v=${System.currentTimeMillis()}" else "?v=${System.currentTimeMillis()}"
                        bytes = fetchBytes(url + bust, referer, onProgress)
                    }
                    if (bytes.size >= 20) return@withContext bytes
                    lastError = JmException.Parse("empty image")
                } catch (e: JmException) {
                    lastError = e
                }
            }
        }
        throw lastError ?: JmException.Parse("image download failed")
    }

    private fun fetchBytes(
        url: String,
        referer: String,
        onProgress: ((Long, Long) -> Unit)?,
    ): ByteArray {
        val builder = Request.Builder()
            .url(url)
            .header("user-agent", JmConstants.UA_CONTENT)
            .header("accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
        if (referer.isNotBlank()) builder.header("Referer", referer)
        val call = clients().image.newCall(builder.get().build())
        val response: Response = try {
            call.execute()
        } catch (e: SocketTimeoutException) {
            throw JmException.Timeout(e)
        } catch (e: UnknownHostException) {
            throw JmException.Dns(e)
        } catch (e: SSLException) {
            throw JmException.Tls(e)
        } catch (e: java.io.IOException) {
            throw if (settings().IsHttpProxy != 0) JmException.Proxy(e) else JmException.Network(e)
        }
        response.use { resp ->
            if (!resp.isSuccessful) {
                val body = runCatching { resp.body?.string() }.getOrNull().orEmpty()
                if (isCloudflare(resp.code, body)) throw JmException.Cloudflare()
                throw JmException.Http(resp.code)
            }
            val body = resp.body ?: throw JmException.Parse("empty body")
            val total = body.contentLength()
            val out = ByteArrayOutputStream(if (total > 0) total.toInt() else 64 * 1024)
            body.byteStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                var readTotal = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    readTotal += read
                    onProgress?.invoke(readTotal, total)
                }
            }
            return out.toByteArray()
        }
    }
}
