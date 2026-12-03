package com.island.phone.ai.parse

// 解析层自己的小型 JSON 结构：不依赖安卓，纯文字进、结构出，在普通单元测试里就能跑

sealed class JsonValue

data class JsonObject(val fields: Map<String, JsonValue>) : JsonValue() {
    operator fun get(key: String): JsonValue? = fields[key]
}

data class JsonArray(val items: List<JsonValue>) : JsonValue()

data class JsonString(val value: String) : JsonValue()

data class JsonNumber(val value: Double) : JsonValue()

data class JsonBool(val value: Boolean) : JsonValue()

object JsonNull : JsonValue()

// 数字转文字：整数不带小数点
fun numberText(d: Double): String =
    if (!d.isNaN() && !d.isInfinite() && d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

// 取文字：数字和布尔也按文字给出
fun JsonObject.string(key: String): String? = when (val v = fields[key]) {
    is JsonString -> v.value
    is JsonNumber -> numberText(v.value)
    is JsonBool -> v.value.toString()
    else -> null
}

// 取数字：写成文字的数字也认
fun JsonObject.number(key: String): Double? = when (val v = fields[key]) {
    is JsonNumber -> v.value
    is JsonString -> v.value.trim().toDoubleOrNull()
    else -> null
}

// 取真假：写成 "true"、"false" 文字的也认
fun JsonObject.bool(key: String): Boolean? = when (val v = fields[key]) {
    is JsonBool -> v.value
    is JsonString -> when (v.value.trim().lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }
    else -> null
}

fun JsonObject.array(key: String): List<JsonValue>? = (fields[key] as? JsonArray)?.items

fun JsonObject.obj(key: String): JsonObject? = fields[key] as? JsonObject

// 一串文字：数组里的文字去掉空的；只写了一个文字也当一项
fun JsonValue?.toStringList(): List<String> = when (this) {
    is JsonArray -> items.mapNotNull { item ->
        (item as? JsonString)?.value?.trim()?.takeIf { it.isNotEmpty() }
    }
    is JsonString -> value.trim().let { if (it.isEmpty()) emptyList() else listOf(it) }
    else -> emptyList()
}
