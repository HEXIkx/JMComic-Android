package com.jmcomic.android.core.net

import com.jmcomic.android.data.settings.AppSettings

/** 把接口返回的相对图片路径拼成 Coil/阅读器可用的完整 URL。 */
object JmImageUrls {

    fun image(path: String, settings: AppSettings, config: JmConfigRepository): String {
        if (path.isBlank()) return ""
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        val base = config.imageBase(settings).base.trimEnd('/')
        return base + if (path.startsWith("/")) path else "/$path"
    }

    fun cover(path: String, settings: AppSettings, config: JmConfigRepository): String =
        image(path, settings, config)

    fun apiBase(settings: AppSettings, config: JmConfigRepository): String =
        config.apiBase(settings).base

    fun webUrl(path: String, settings: AppSettings, config: JmConfigRepository): String {
        if (path.startsWith("http")) return path
        val base = config.webBase(settings).base.trimEnd('/')
        return base + if (path.startsWith("/")) path else "/$path"
    }
}
