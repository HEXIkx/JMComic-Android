package com.jmcomic.android.core.protocol

/** 统一错误类型；UI 根据类型给出本地化文案与重试建议。 */
sealed class JmException(message: String, cause: Throwable? = null) : Exception(message, cause) {

    class Network(cause: Throwable? = null) : JmException("network error", cause)
    class Timeout(cause: Throwable? = null) : JmException("timeout", cause)
    class Dns(cause: Throwable? = null) : JmException("dns error", cause)
    class Proxy(cause: Throwable? = null) : JmException("proxy error", cause)
    class Tls(cause: Throwable? = null) : JmException("tls error", cause)

    class Http(val statusCode: Int, val body: String = "") :
        JmException("http $statusCode")

    class Cloudflare(val body: String = "") : JmException("cloudflare challenge")

    class Api(val code: Int, val serverMessage: String = "") :
        JmException("api code $code: $serverMessage")

    class Parse(message: String, cause: Throwable? = null) : JmException(message, cause)

    class AuthRequired : JmException("login required")

    /** 服务端业务响应要求登录（token 过期或会话被踢）；与本地未登录的 AuthRequired 区分。 */
    class LoginRequired(val serverMessage: String = "") : JmException("login required by server: $serverMessage")

    class NotFound : JmException("not found")

    class UnderReview : JmException("under review")

    class Cancelled : JmException("cancelled")

    class Save(message: String, cause: Throwable? = null) : JmException(message, cause)
}
