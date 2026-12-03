package com.island.phone.ai.parse

// 模型有时会多套一层外壳，或者把数组写成一行一个对象，或者只写了一个对象。
// 这里统一拆成真正要的东西。对应《07_输出格式总表》第三部分第 2 节的第 6 条。
object ShapeFix {
    private val wrapperKeys = listOf("messages", "list", "result", "results", "items", "data", "replies", "reply", "output")

    // 取出「该是数组」的那一层。认不出返回空
    fun asItems(values: List<JsonValue>, extraKeys: List<String> = emptyList()): List<JsonValue>? {
        if (values.isEmpty()) return null
        // 一行一个对象，没有外层数组
        if (values.size > 1) return values
        return unwrap(values[0], extraKeys + wrapperKeys, 0)
    }

    private fun unwrap(v: JsonValue, keys: List<String>, depth: Int): List<JsonValue>? {
        if (depth > 4) return null
        return when (v) {
            is JsonArray -> v.items
            is JsonObject -> {
                var found: List<JsonValue>? = null
                for (k in keys) {
                    val inner = v.fields[k] ?: continue
                    if (inner is JsonArray) {
                        found = inner.items
                        break
                    }
                    if (inner is JsonObject) {
                        val r = unwrap(inner, keys, depth + 1)
                        if (r != null) {
                            found = r
                            break
                        }
                    }
                }
                // 没有外壳，就是只写了一个对象
                found ?: listOf(v)
            }
            else -> null
        }
    }

    // 在回复里找带指定字段的那个对象（外面多套了几层也找得到）
    fun findObject(values: List<JsonValue>, mustHave: List<String>): JsonObject? {
        for (v in values) {
            val r = search(v, mustHave, 0)
            if (r != null) return r
        }
        return null
    }

    private fun search(v: JsonValue, mustHave: List<String>, depth: Int): JsonObject? {
        if (depth > 4 || v !is JsonObject) return null
        if (mustHave.any { v.fields.containsKey(it) }) return v
        for (child in v.fields.values) {
            val r = search(child, mustHave, depth + 1)
            if (r != null) return r
        }
        return null
    }
}
