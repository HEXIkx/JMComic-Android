package com.jmcomic.android.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** 应用内语言：0 跟随系统 / 1 简体 / 2 繁体 / 3 英文。 */
object LocaleUtil {
    private const val PREFS = "jm_boot"
    private const val KEY = "language"

    fun remember(context: Context, mode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, mode).apply()
    }

    fun applyLanguage(context: Context, mode: Int) {
        remember(context, mode)
        (context as? Activity)?.recreate()
    }

    fun wrap(base: Context): Context {
        val mode = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, 0)
        val locale = localeOf(mode) ?: return base
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    fun localeOf(mode: Int): Locale? = when (mode) {
        1 -> Locale.SIMPLIFIED_CHINESE
        2 -> Locale.TRADITIONAL_CHINESE
        3 -> Locale.ENGLISH
        else -> null
    }
}
