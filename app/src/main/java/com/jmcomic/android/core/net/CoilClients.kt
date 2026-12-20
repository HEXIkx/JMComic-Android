package com.jmcomic.android.core.net

import android.content.Context
import coil.ImageLoader
import com.jmcomic.android.data.settings.AppSettings
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Coil 封面/评论头像用的网络客户端：与 API 客户端共享代理、DoH 与 IP 分流设置。 */
object CoilClients {

    fun buildImageLoader(
        context: Context,
        settings: AppSettings,
        config: JmConfigRepository,
    ): ImageLoader {
        val dns = IpShunt.dnsFor(settings, config, null)
        val builder = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
        if (dns != null) builder.dns(dns)
        ProxyProvider.apply(builder, settings)
        return ImageLoader.Builder(context)
            .okHttpClient(builder.build())
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(java.io.File(context.cacheDir, "image_cache"))
                    .maxSizeBytes(COVER_DISK_CACHE_BYTES)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    /** 封面/头像磁盘缓存上限 256MB，超限由 Coil DiskCache 自动 LRU 淘汰。 */
    const val COVER_DISK_CACHE_BYTES = 256L * 1024 * 1024
}
