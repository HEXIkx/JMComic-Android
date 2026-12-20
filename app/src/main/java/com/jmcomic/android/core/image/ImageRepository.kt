package com.jmcomic.android.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmImageUrls
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

sealed interface PageImage {
    data class Still(val bitmap: Bitmap) : PageImage
    data class Animated(
        val bytes: ByteArray,
        val isGif: Boolean,
        val targetWidth: Int = 0,
        val ratio: Float = 0.7f,
    ) : PageImage
}

/**
 * 阅读器图片管线：网络/磁盘/内存三级缓存 -> 分块还原 -> 缩放。
 * 内存上限取设置值与堆上限/4 的较小值，避免大图把进程撑爆。
 */
class ImageRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    private val api: JmApiClient,
) {
    private val diskDir = File(context.cacheDir, "page_cache")
    private val cleanPrefs = context.getSharedPreferences("cache_clean", Context.MODE_PRIVATE)

    private val memory = object : android.util.LruCache<String, Bitmap>(memoryLimitKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    // GIF/动图字节不驻留阅读页状态后，再用一个 48MB 的字节级内存 LRU 兜住最近看过的动图，
    // 超限时 LruCache 自动淘汰；淘汰后仍可从磁盘缓存秒读，不需要重新走网络。
    private val animatedMemory = object : android.util.LruCache<String, PageImage.Animated>(48 * 1024) {
        override fun sizeOf(key: String, value: PageImage.Animated): Int = (value.bytes.size / 1024).coerceAtLeast(1)
    }

    private val diskLock = Any()
    private var diskWrites = 0

    private fun memoryLimitKb(): Int {
        val heapKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val configured = settings.current().MemCacheSize * 1024
        return minOf(configured, heapKb / 4).coerceAtLeast(16 * 1024)
    }

    fun trimMemory() {
        if (memory.maxSize() != memoryLimitKb()) {
            memory.resize(memoryLimitKb())
        }
        trimPageDisk()
    }

    private fun pageDiskCapBytes(): Long =
        (settings.current().DiskCacheSize.coerceIn(128, 20480).toLong() * 1024 * 1024)
            .coerceAtMost(AUTO_PAGE_CACHE_MAX_BYTES)

    private fun pageDiskAgeMs(): Long = minOf(
        settings.current().DiskCacheDay.coerceAtLeast(1).toLong(),
        7L,
    ) * 24 * 3600 * 1000

    /** 按 LRU（访问时刷 lastModified）裁剪阅读页磁盘缓存，返回回收字节。 */
    private fun trimPageDisk(): Long {
        val files = diskDir.listFiles() ?: return 0L
        val maxBytes = pageDiskCapBytes()
        val maxAge = pageDiskAgeMs()
        val now = System.currentTimeMillis()
        var total = 0L
        var freed = 0L
        files.sortedByDescending { it.lastModified() }.forEach { file ->
            val size = file.length()
            val expired = now - file.lastModified() > maxAge
            if (expired || total + size > maxBytes) {
                if (file.delete()) freed += size
            } else {
                total += size
            }
        }
        return freed
    }

    /**
     * 定期自动清理缓存（启动时 + 每 6 小时一次，也可手动 force）：
     * 阅读页磁盘缓存裁剪到有效上限（min(设置 DiskCacheSize, 256MB)，7 天未访问删除）；
     * 另清理过期日志与 Coil 封面磁盘缓存（Coil 自身按 256MB LRU 上限）；内存 LRU 保留不动。
     */
    suspend fun autoCleanCache(force: Boolean = false): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val last = cleanPrefs.getLong("last_auto_clean", 0L)
        if (!force && now - last < AUTO_CLEAN_INTERVAL_MS) return@withContext 0L
        var freed = trimPageDisk()
        // Coil 封面磁盘缓存（image_cache）：配置上限 256MB 由 Coil 自动 LRU，这里额外删除 7 天未访问文件。
        val coverDir = File(context.cacheDir, "image_cache")
        coverDir.listFiles()?.forEach { file ->
            if (now - file.lastModified() > 7L * 24 * 3600 * 1000) {
                val len = if (file.isDirectory) 0L else file.length()
                if (file.deleteRecursively()) freed += len
            }
        }
        // 日志文件只保留最近 7 天；其余零散临时下载文件一并清理。
        File(context.filesDir, "logs").listFiles()?.forEach { file ->
            if (now - file.lastModified() > 7L * 24 * 3600 * 1000) {
                val len = if (file.isDirectory) 0L else file.length()
                if (file.deleteRecursively()) freed += len
            }
        }
        cleanPrefs.edit().putLong("last_auto_clean", now).apply()
        freed
    }

    companion object {
        /** 自动清理上限：即使设置里 DiskCacheSize 是 10GB，阅读页磁盘缓存也不超过 256MB。 */
        const val AUTO_PAGE_CACHE_MAX_BYTES = 256L * 1024 * 1024
        const val AUTO_CLEAN_INTERVAL_MS = 6L * 3600 * 1000
    }

    /**
     * [path] 为接口相对图片路径；[epsId] 与 [scrambleId] 用于分块还原；
     * [picName] 为文件主名（分块数计算依赖它）。
     */
    suspend fun loadPage(
        path: String,
        epsId: Long,
        scrambleId: Long,
        picName: String,
        targetWidth: Int,
        memoryKey: String,
        useAnimation: Boolean,
    ): PageImage? = withContext(Dispatchers.IO) {
        val key = "$memoryKey@${(targetWidth / 64).coerceAtLeast(1)}"
        memory.get(key)?.let { if (!it.isRecycled) return@withContext PageImage.Still(it) }
        if (useAnimation) {
            animatedMemory.get(key)?.let { return@withContext it }
        }

        val bytes = loadBytes(path) ?: return@withContext null
        if (bytes.size < 20) return@withContext null

        val animated = ImageDescrambler.isAnimated(bytes)
        if (animated && useAnimation) {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) }
                // 超大 GIF（单边 > 12000px）动画解码极易 OOM，退回首帧采样位图。
                val tooHuge = bounds.outWidth > 12000 || bounds.outHeight > 12000
                if (!tooHuge) {
                    val ratio = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                        bounds.outWidth.toFloat() / bounds.outHeight.toFloat()
                    } else {
                        0.7f
                    }
                    return@withContext PageImage.Animated(
                        bytes,
                        bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte(),
                        targetWidth = targetWidth,
                        ratio = ratio.coerceIn(0.1f, 4f),
                    ).also { animatedMemory.put(key, it) }
                }
            }
        }

        val bitmap = decodeAndProcess(bytes, epsId, scrambleId, picName, targetWidth)
            ?: return@withContext null
        memory.put(key, bitmap)
        return@withContext PageImage.Still(bitmap)
    }

    /** 保存图片/查看原图时使用：返回还原后的完整尺寸位图。 */
    suspend fun loadFullBitmap(
        path: String,
        epsId: Long,
        scrambleId: Long,
        picName: String,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val bytes = loadBytes(path) ?: return@withContext null
        decodeAndProcess(bytes, epsId, scrambleId, picName, 0)
    }

    suspend fun rawBytes(path: String): ByteArray? = withContext(Dispatchers.IO) { loadBytes(path) }

    /** 切换图片分流后清掉内存缓存，让当前页重新走新线路。 */
    fun clearMemoryCache() {
        memory.evictAll()
        animatedMemory.evictAll()
    }

    /** 已下载图片：落盘时已完成分块还原，这里只做采样解码。 */
    fun decodeDownloaded(bytes: ByteArray, targetWidth: Int): PageImage.Still? {
        val bitmap = decodeAndProcess(bytes, 0L, 0L, "", targetWidth) ?: return null
        return PageImage.Still(bitmap)
    }

    private suspend fun loadBytes(path: String): ByteArray? {
        // 阅读页图片始终走本地磁盘缓存：内存只保留当前位置附近几页，淘汰后倒回来看过的页
        // 直接从磁盘读，不再重新下载；磁盘缓存上限/天数仍按设置里的 DiskCacheSize / DiskCacheDay 清理。
        val disk = diskFile(path)
        if (disk.isFile) {
            val cached = runCatching { disk.readBytes() }.getOrNull()
            if (cached != null && cached.size >= 20) {
                runCatching { disk.setLastModified(System.currentTimeMillis()) }
                return cached
            }
        }
        return try {
            val bytes = api.fetchImage(path)
            if (bytes.size >= 20) {
                runCatching {
                    diskDir.mkdirs()
                    disk.writeBytes(bytes)
                }
                maybeTrimDisk()
            }
            bytes
        } catch (_: Throwable) {
            if (disk.isFile) disk.readBytes() else null
        }
    }

    private fun maybeTrimDisk() {
        val runTrim = synchronized(diskLock) {
            diskWrites++
            diskWrites % 10 == 0
        }
        if (!runTrim) return
        runCatching { trimPageDisk() }
    }

    private fun diskFile(path: String): File {
        val key = MessageDigest.getInstance("MD5").digest(path.toByteArray()).joinToString("") {
            "%02x".format(it)
        }
        return File(diskDir, key)
    }

    private fun decodeAndProcess(
        bytes: ByteArray,
        epsId: Long,
        scrambleId: Long,
        picName: String,
        targetWidth: Int,
    ): Bitmap? = try {
        decodeAndProcessInternal(bytes, epsId, scrambleId, picName, targetWidth)
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Throwable) {
        null
    }

    private fun decodeAndProcessInternal(
        bytes: ByteArray,
        epsId: Long,
        scrambleId: Long,
        picName: String,
        targetWidth: Int,
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        if (targetWidth > 0) {
            while (bounds.outWidth / (sample * 2) >= targetWidth * 2) sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null

        // 先还原分块，再套 EXIF 方向：分块边界基于原始存储方向的高度。
        // 分块数完全按桌面端 ToolUtil.GetSegmentationNum 计算（图片名不带扩展名）。
        val num = ImageDescrambler.segmentCount(epsId, scrambleId, picName)
        if (num > 1) {
            com.jmcomic.android.core.util.AppLog.log(
                "image", "descramble eps=$epsId scramble=$scrambleId name=$picName num=$num dim=${bitmap.width}x${bitmap.height}"
            )
            bitmap = ImageDescrambler.restore(bitmap, bounds.outHeight, num)
        }
        val orientation = ImageDescrambler.readExifOrientation(bytes)
        if (orientation != 1) {
            bitmap = applyOrientation(bitmap, orientation)
        }
        if (targetWidth > 0 && bitmap.width > targetWidth) {
            val ratio = targetWidth.toFloat() / bitmap.width
            val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }
        return bitmap
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            3 -> matrix.postRotate(180f)
            6 -> matrix.postRotate(90f)
            8 -> matrix.postRotate(270f)
            2 -> matrix.postScale(-1f, 1f)
            4 -> matrix.postScale(1f, -1f)
            5 -> {
                matrix.postRotate(90f); matrix.postScale(-1f, 1f)
            }
            7 -> {
                matrix.postRotate(270f); matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    /** 保存当前页到系统相册使用：把位图写入 MediaStore.Pictures。 */
    suspend fun saveToGallery(bitmap: Bitmap, displayName: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/JMComic")
            }
            val uri = context.contentResolver.insert(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            ) ?: return@runCatching false
            context.contentResolver.openOutputStream(uri)?.use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }
}
