package com.jmcomic.android.ui.common

import com.jmcomic.android.core.protocol.JmException

/** 把异常翻译成用户能看懂的中文提示。 */
fun Throwable.userMessage(): String = when (this) {
    is JmException.Network -> "网络连接失败，请检查网络或代理设置"
    is JmException.Timeout -> "连接超时，请重试"
    is JmException.Dns -> "域名解析失败，可在设置中开启 DoH 或切换分流"
    is JmException.Proxy -> "代理连接失败，请检查代理地址"
    is JmException.Tls -> "TLS 握手失败，请尝试切换分流或关闭代理"
    is JmException.Cloudflare -> "被 Cloudflare 拦截，请切换分流/图片 DNS，或稍后重试"
    is JmException.Http -> "服务器返回 HTTP ${statusCode}"
    is JmException.Api -> {
        val detail = serverMessage.trim()
        when {
            detail.isNotBlank() -> detail
            code == 401 || code == 403 -> "登录状态失效，请重新登录"
            else -> "接口错误（code=$code）"
        }
    }
    is JmException.Parse -> "数据解析失败，可能是服务端变更；请重试或检查更新"
    is JmException.AuthRequired -> "请先登录"
    is JmException.LoginRequired -> "登录状态已失效，请重新登录"
    is JmException.NotFound -> "内容不存在或已下架"
    is JmException.UnderReview -> "该内容正在审核中"
    is JmException.Save -> "保存失败：${message ?: ""}"
    is JmException.Cancelled -> "已取消"
    else -> message?.takeIf { it.isNotBlank() } ?: "未知错误（${this::class.simpleName}）"
}
