package com.jmcomic.android.util

import android.content.Context
import android.net.Uri
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.data.settings.SettingControl
import com.jmcomic.android.data.settings.SettingsSchema

/**
 * 桌面版 config.ini（QSettings INI 格式）导入：
 * 只导入 85 项保留设置中能映射的键；密码/屏蔽词列表等不迁移，避免格式不兼容。
 */
object ConfigIniImporter {

    data class Result(val success: Boolean, val count: Int = 0, val message: String = "")

    fun import(context: Context, uri: Uri): Result {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull() ?: return Result(false, message = "无法读取文件")

        val pairs = mutableListOf<Pair<String, String>>()
        var inSection = false
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) return@forEach
            if (line.startsWith("[")) {
                inSection = true
                return@forEach
            }
            if (!inSection || !line.contains('=')) return@forEach
            val key = line.substringBefore('=').trim()
            val value = line.substringAfter('=').trim()
            if (key.isNotEmpty()) pairs.add(key to value)
        }
        if (pairs.isEmpty()) return Result(false, message = "没有可导入的设置")

        var count = 0
        var settings = AppGraph.settings.current()
        for ((key, rawValue) in pairs) {
            val item = SettingsSchema.find(key) ?: continue
            if (key == "Password") continue
            val control = item.control
            val value: Any? = when (control) {
                is SettingControl.Toggle -> parseBool(rawValue)
                is SettingControl.Choice -> rawValue.toIntOrNull() ?: parseBool(rawValue)
                is SettingControl.Slider -> rawValue.toIntOrNull() ?: parseBool(rawValue)
                is SettingControl.Text, is SettingControl.Action -> rawValue
                is SettingControl.Info -> rawValue.toIntOrNull() ?: rawValue
            } ?: continue
            val safeValue: Any = value ?: continue
            settings = runCatching { item.set(settings, safeValue) }.getOrElse { continue }
            count++
        }
        if (count > 0) {
            AppGraph.settings.update { settings }
        }
        return Result(count > 0, count, if (count > 0) "" else "没有匹配的设置项")
    }

    private fun parseBool(raw: String): Int? = when (raw.trim().lowercase()) {
        "true", "1", "yes", "on" -> 1
        "false", "0", "no", "off" -> 0
        else -> null
    }
}
