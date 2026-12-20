package com.jmcomic.android.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.exifinterface.media.ExifInterface
import com.jmcomic.android.core.protocol.JmCrypto
import java.io.ByteArrayInputStream

/**
 * 禁漫图片纵向分块还原。算法与桌面端 ToolUtil.SegmentationPicture 一致：
 * 把图片按高度切成 num 块，再逆序拼回。
 */
object ImageDescrambler {

    fun segmentCount(epsId: Long, scrambleId: Long, pictureName: String): Int =
        JmCrypto.segmentCount(epsId, scrambleId, pictureName)

    fun isAnimated(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        // GIF
        if (bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()) return true
        // WebP: RIFF....WEBP + ANIM/ANMF
        if (bytes.size > 32 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            val header = String(bytes, 12, (bytes.size - 12).coerceAtMost(64), Charsets.ISO_8859_1)
            return header.contains("ANIM") || header.contains("ANMF")
        }
        // APNG: acTL chunk
        return bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            String(bytes, 12, (bytes.size - 12).coerceAtMost(256), Charsets.ISO_8859_1).contains("acTL")
    }

    fun readExifOrientation(bytes: ByteArray): Int = runCatching {
        ByteArrayInputStream(bytes).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
    }.getOrDefault(1)

    /** 在原图整高上计算分块边界（与桌面端 floor(h/num) 余数归最后一块一致）。 */
    fun blockBoundaries(originalHeight: Int, num: Int): List<Int> {
        if (num <= 1 || originalHeight <= 0) return listOf(0, originalHeight)
        val copy = originalHeight / num
        val boundaries = ArrayList<Int>(num + 1)
        boundaries.add(0)
        var total = 0
        for (i in 0 until num) {
            total += if (i == num - 1) originalHeight - copy * (num - 1) else copy
            boundaries.add(total)
        }
        return boundaries
    }

    /**
     * 自动选择分块数：对候选块数分别计算还原后接缝处的像素连续性
     * （正确块数会让接缝几乎无缝），避免因图片名/接口差异算错块数导致条纹错乱。
     * 若所有候选都不比普通行间差异平滑，则认为图片未被分块（无需还原）。
     */
    fun restoreAuto(bitmap: Bitmap, originalHeight: Int, epsId: Long, scrambleId: Long, pictureName: String): Bitmap {
        if (scrambleId <= 0L || epsId < scrambleId || bitmap.height <= 2) return bitmap
        val formula = segmentCount(epsId, scrambleId, pictureName)
        val best = bestSegmentNum(bitmap)
        if (best <= 1) {
            com.jmcomic.android.core.util.AppLog.log(
                "image", "descramble skip eps=$epsId name=$pictureName formula=$formula dim=${bitmap.width}x${bitmap.height}"
            )
            return bitmap
        }
        com.jmcomic.android.core.util.AppLog.log(
            "image", "descramble eps=$epsId name=$pictureName formula=$formula auto=$best dim=${bitmap.width}x${bitmap.height}"
        )
        return restore(bitmap, originalHeight, best)
    }

    /** 返回 0/1 表示图片看起来没有被分块打乱。 */
    private fun bestSegmentNum(bitmap: Bitmap): Int {
        val h = bitmap.height
        if (h < 40) return 0
        val baseline = baselineRowDiff(bitmap)
        if (baseline <= 0.0) return 0
        var bestNum = 0
        var bestRatio = Double.MAX_VALUE
        var secondRatio = Double.MAX_VALUE
        for (num in 2..20 step 2) {
            val ratio = seamRatio(bitmap, num, baseline)
            if (ratio < bestRatio) {
                secondRatio = bestRatio
                bestRatio = ratio
                bestNum = num
            } else if (ratio < secondRatio) {
                secondRatio = ratio
            }
        }
        // 未打乱的图片任何块数都会在接缝处产生明显不连续；要求接缝比普通行间差
        // 更平滑且明显优于次优块数，才认定确实需要还原。
        val margin = bestRatio < secondRatio * 0.7
        return if (bestRatio <= 0.9 && margin) bestNum else 0
    }

    private fun baselineRowDiff(bitmap: Bitmap): Double {
        val h = bitmap.height
        val w = bitmap.width
        if (h < 4 || w < 4) return 0.0
        var total = 0.0
        var count = 0
        var y = 2
        while (y < h - 2 && count < 48) {
            total += rowDiff(bitmap, y, y + 1)
            count++
            y += (h / 48).coerceAtLeast(1)
        }
        return if (count > 0) total / count else 0.0
    }

    private fun seamRatio(bitmap: Bitmap, num: Int, baseline: Double): Double {
        val b = blockBoundaries(bitmap.height, num)
        if (b.size < 3) return Double.MAX_VALUE
        // 还原后的接缝 = 原图第 i 块底行 + 第 i-1 块顶行（块顺序反转后相邻）。
        var total = 0.0
        var count = 0
        for (i in 1 until b.size - 1) {
            val y1 = b[i + 1] - 1
            val y2 = b[i - 1]
            if (y1 <= 0 || y2 < 0 || y1 >= bitmap.height || y2 >= bitmap.height) continue
            total += rowDiff(bitmap, y1, y2)
            count++
        }
        if (count == 0) return Double.MAX_VALUE
        return (total / count) / baseline
    }

    /** 两行之间抽样像素的平均绝对差。 */
    private fun rowDiff(bitmap: Bitmap, y1: Int, y2: Int): Double {
        val w = bitmap.width
        val step = (w / 64).coerceAtLeast(1)
        var total = 0.0
        var count = 0
        var x = step / 2
        while (x < w) {
            val a = bitmap.getPixel(x, y1)
            val b = bitmap.getPixel(x, y2)
            total += kotlin.math.abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) +
                kotlin.math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) +
                kotlin.math.abs((a and 0xFF) - (b and 0xFF))
            count++
            x += step
        }
        return if (count > 0) total / count else 0.0
    }

    /** 把已经解码的位图按原图高度还原（用于采样解码后的位图）。 */
    fun restore(bitmap: Bitmap, originalHeight: Int, num: Int): Bitmap {
        if (num <= 1 || bitmap.height <= 1) return bitmap
        val boundaries = blockBoundaries(originalHeight, num)
        val scale = bitmap.height.toFloat() / originalHeight.toFloat()
        val scaled = boundaries.map { (it * scale).toInt().coerceIn(0, bitmap.height) }
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        var destY = 0
        for (i in num - 1 downTo 0) {
            val top = scaled[i]
            val bottom = scaled[i + 1]
            if (bottom <= top) continue
            val srcRect = Rect(0, top, bitmap.width, bottom)
            val destRect = Rect(0, destY, bitmap.width, destY + (bottom - top))
            canvas.drawBitmap(bitmap, srcRect, destRect, paint)
            destY += bottom - top
        }
        return out
    }
}
