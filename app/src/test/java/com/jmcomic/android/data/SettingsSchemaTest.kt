package com.jmcomic.android.data

import com.jmcomic.android.data.settings.AppSettings
import com.jmcomic.android.data.settings.SettingControl
import com.jmcomic.android.data.settings.SettingsSchema
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSchemaTest {

    @Test
    fun schemaHasAllRetainedOptions() {
        // 81 项桌面保留选项 + 1 个 Android 专用选项 + 3 个 Android 操作入口（自动阅读 4 项已移除）
        assertEquals(85, SettingsSchema.items.size)
        assertEquals(SettingsSchema.items.size, SettingsSchema.items.map { it.key }.toSet().size)
        val androidActions = setOf("Backup", "ClearCache", "ImportDesktopConfig")
        assertEquals(85, SettingsSchema.items.count { it.key !in androidActions } + androidActions.size)
    }

    @Test
    fun removedWaifu2xOptionsAreNotPresent() {
        val removed = listOf(
            "IsOpenWaifu", "LookModelName", "DownloadAuto", "BatchSrScale",
            "PreDownWaifu2x", "IsSkipPic", "Waifu2xTileSize",
        )
        removed.forEach { key ->
            assertTrue("应移除超分设置 $key", SettingsSchema.find(key) == null)
        }
    }

    @Test
    fun defaultsMatchDesktop() {
        val s = AppSettings()
        assertEquals(5, s.MultiNum)
        assertEquals(1, s.LookReadMode)
        assertEquals(512, s.MemCacheSize)
        assertEquals("104.18.227.172", s.PreferCDNIP)
        assertEquals(2, s.TitleLine)
        assertEquals(80, s.CategorySize)
    }

    @Test
    fun everyItemCanReadAndWrite() {
        var settings = AppSettings()
        SettingsSchema.items.forEach { item ->
            item.get(settings)
            val control = item.control
            val value: Any = when (control) {
                is SettingControl.Toggle -> 1
                is SettingControl.Choice -> control.options.first().value
                is SettingControl.Slider -> control.min
                is SettingControl.Text -> "test"
                is SettingControl.Action -> ""
                is SettingControl.Info -> 0
            }
            settings = item.set(settings, value)
        }
        assertEquals(85, SettingsSchema.items.size)
    }

    @Test
    fun settingsJsonRoundTrip() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val settings = AppSettings(ThemeIndex = 2, Language = 2, ForbidWords = listOf("test"))
        val raw = json.encodeToString(AppSettings.serializer(), settings)
        val restored = json.decodeFromString(AppSettings.serializer(), raw)
        assertEquals(settings, restored)
    }
}
