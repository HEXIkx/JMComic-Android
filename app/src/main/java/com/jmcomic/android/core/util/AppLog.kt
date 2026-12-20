package com.jmcomic.android.core.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 极简文件日志：按大小轮转，供「设置-日志」查看。 */
object AppLog {
    private const val MAX_SIZE = 512 * 1024
    private const val MAX_FILES = 3
    private var dir: File? = null
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault())

    fun init(context: Context) {
        dir = File(context.filesDir, "logs").apply { mkdirs() }
        log("App", "start v${com.jmcomic.android.BuildConfig.VERSION_NAME}")
    }

    @Synchronized
    fun log(tag: String, message: String) {
        val root = dir ?: return
        runCatching {
            val file = File(root, "jmcomic.log")
            if (file.length() > MAX_SIZE) rotate(root)
            file.appendText("${timeFormat.format(Date())} [$tag] $message\n")
        }
    }

    private fun rotate(root: File) {
        for (i in MAX_FILES - 1 downTo 1) {
            val from = File(root, if (i == 1) "jmcomic.log" else "jmcomic.$i.log")
            val to = File(root, "jmcomic.${i + 1}.log")
            if (from.isFile) from.renameTo(to)
        }
    }
}
