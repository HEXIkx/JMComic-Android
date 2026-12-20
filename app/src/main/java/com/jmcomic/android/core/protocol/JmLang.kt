package com.jmcomic.android.core.protocol

import com.jmcomic.android.data.settings.AppSettings

/** 接口语言参数：桌面 Language=2 时使用繁体（TW），其余用 CN。 */
fun AppSettings.apiLang(): String = if (Language == 2) "TW" else "CN"
