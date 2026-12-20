package com.jmcomic.android.core.parse

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 接口字段类型不稳定（同一字段在不同接口可能是字符串/数字/数组），
 * 统一用这些容错函数取值，避免一个字段类型变化导致整页解析失败。
 */

fun JsonElement?.textOrNull(): String? = when (this) {
    null, JsonNull -> null
    is JsonPrimitive -> contentOrNull ?: toString()
    else -> null
}

fun JsonElement?.text(): String = textOrNull() ?: ""

fun JsonElement?.intOr(default: Int = 0): Int = when (this) {
    null, JsonNull -> default
    is JsonPrimitive -> intOrNull ?: contentOrNull?.toIntOrNull() ?: default
    else -> default
}

fun JsonElement?.longOr(default: Long = 0L): Long = when (this) {
    null, JsonNull -> default
    is JsonPrimitive -> longOrNull ?: contentOrNull?.toLongOrNull() ?: default
    else -> default
}

fun JsonElement?.boolOr(default: Boolean = false): Boolean = when (this) {
    null, JsonNull -> default
    is JsonPrimitive -> booleanOrNull ?: when (contentOrNull?.trim()?.lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> default
    }
    else -> default
}

fun JsonElement?.stringList(): List<String> = when (this) {
    null, JsonNull -> emptyList()
    is JsonArray -> mapNotNull { it.textOrNull()?.takeIf(String::isNotBlank) }
    is JsonPrimitive -> textOrNull()?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
    else -> emptyList()
}

fun JsonObject.textOf(key: String): String = this[key].text()

fun JsonObject.textOrNull(key: String): String? = this[key].textOrNull()

fun JsonObject.intOf(key: String, default: Int = 0): Int = this[key].intOr(default)

fun JsonObject.longOf(key: String, default: Long = 0L): Long = this[key].longOr(default)

fun JsonObject.boolOf(key: String, default: Boolean = false): Boolean = this[key].boolOr(default)

fun JsonObject.arrayOf(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())

fun JsonObject.objOf(key: String): JsonObject? = this[key] as? JsonObject
