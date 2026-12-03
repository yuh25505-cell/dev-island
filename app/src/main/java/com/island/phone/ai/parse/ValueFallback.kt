package com.island.phone.ai.parse

// 取值兜底表。对应《07_输出格式总表》第三部分第 4 条的整张表。
// 做成一份数据表，代码读表，不在各处写死。新增有固定取值的字段：先改文档，再在这里加一行。

sealed class FieldRule {
    // 几个固定值里选一个。写错了换成 fallback；fallback 为空：这一项交给调用方定，或者整项丢掉
    class OneOf(
        val allowed: List<String>,
        val fallback: String?,
        val aliases: Map<String, String> = emptyMap(),
    ) : FieldRule()

    // 整数。超出范围按最近的一端算；没写或不是数字按 default
    class Whole(val min: Int, val max: Int, val default: Int) : FieldRule()

    // 小数，规则同上
    class Fraction(val min: Double, val max: Double, val default: Double) : FieldRule()

    // 真假。没写或写不明白按 default
    class YesNo(val default: Boolean) : FieldRule()
}

// 每条规则的名字：「任务.字段」
object FieldKey {
    const val WAKE_ACTION = "wake.action"
    const val CALENDAR_PHONE = "calendar.phone"
    const val MOMENT_VISIBLE = "moment.visible"
    const val STICKY_COLOR = "sticky.color"
    const val MOOD_WEATHER = "mood.weather"
    const val MEITUAN_FOR = "meituan.for"
    const val ALBUM_KIND = "album.kind"
    const val ALBUM_ALBUM = "album.album"
    const val VISION_KIND = "vision.kind"
    const val IMAGE_RATIO = "image.ratio"
    const val DREAM_ENDING = "dream.ending"
    const val MEMORY_TYPE = "memory.type"
    const val MEMORY_PRECISION = "memory.precision"
    const val MEMORY_BASIS = "memory.basis"
    const val MEMORY_IMPORTANCE = "memory.importance"
    const val MEMORY_CONFIDENCE = "memory.confidence"
    const val MEMORY_COMMITMENT = "memory.is_commitment"
    const val THOUGHT_STRENGTH = "thought.strength"
    const val SPY_FROM = "spy.from"
}

// value：整理后的值（没有兜底时为空）；
// fixed：模型写了，但写得不合规，被改过；
// defaulted：模型没写，或者写的不是该有的类型，用了默认值
class Coerced<out T>(val value: T?, val fixed: Boolean, val defaulted: Boolean = false)

object ValueFallback {
    val rules: Map<String, FieldRule> = mapOf(
        FieldKey.WAKE_ACTION to FieldRule.OneOf(
            listOf("explore", "settle", "review", "express", "reach", "rest", "nothing"), "nothing",
        ),
        FieldKey.CALENDAR_PHONE to FieldRule.OneOf(listOf("online", "busy", "offline"), "busy"),
        // 最保守：不会让不该看的人看到
        FieldKey.MOMENT_VISIBLE to FieldRule.OneOf(listOf("all", "friends_part", "hide_user", "self"), "self"),
        FieldKey.STICKY_COLOR to FieldRule.OneOf(listOf("yellow", "pink", "blue", "green", "white"), "yellow"),
        FieldKey.MOOD_WEATHER to FieldRule.OneOf(
            listOf("sunny", "cloudy", "overcast", "rain", "storm", "snow", "fog"), "cloudy",
        ),
        // 按这次是谁触发的点单来定，软件知道，所以这里不给兜底
        FieldKey.MEITUAN_FOR to FieldRule.OneOf(listOf("user", "self"), null),
        FieldKey.ALBUM_KIND to FieldRule.OneOf(listOf("photo", "selfie", "screenshot", "saved"), "photo"),
        // 最保守：当成私密
        FieldKey.ALBUM_ALBUM to FieldRule.OneOf(listOf("normal", "private"), "private"),
        FieldKey.VISION_KIND to FieldRule.OneOf(
            listOf("photo", "selfie", "screenshot", "drawing", "meme"), "photo",
        ),
        FieldKey.IMAGE_RATIO to FieldRule.OneOf(listOf("1:1", "3:4", "4:3", "9:16", "16:9"), "3:4"),
        // 「噎梦」是总表早先的笔误，当成「噩梦」认
        FieldKey.DREAM_ENDING to FieldRule.OneOf(
            listOf("好梦", "噩梦", "怅然", "怪梦", "隐藏"), "怪梦", mapOf("噎梦" to "噩梦"),
        ),
        FieldKey.MEMORY_TYPE to FieldRule.OneOf(
            listOf("event", "commitment", "milestone", "preference", "state", "semantic"),
            "event",
            mapOf(
                "事件" to "event",
                "约定" to "commitment",
                "里程碑" to "milestone",
                "偏好" to "preference",
                "状态" to "state",
                "长期事实" to "semantic",
                "事实" to "semantic",
                "语义" to "semantic",
            ),
        ),
        FieldKey.MEMORY_PRECISION to FieldRule.OneOf(
            listOf("minute", "day", "month", "year", "unknown"), "unknown",
        ),
        FieldKey.MEMORY_BASIS to FieldRule.OneOf(
            listOf("source_timestamp", "stated_in_text", "inferred", "unknown"), "unknown",
        ),
        FieldKey.MEMORY_IMPORTANCE to FieldRule.Whole(1, 5, 3),
        FieldKey.MEMORY_CONFIDENCE to FieldRule.Fraction(0.0, 1.0, 0.5),
        FieldKey.MEMORY_COMMITMENT to FieldRule.YesNo(false),
        FieldKey.THOUGHT_STRENGTH to FieldRule.Whole(1, 10, 5),
        // 查岗一对一里 from 只能是 them、me，别的丢掉这一项
        FieldKey.SPY_FROM to FieldRule.OneOf(listOf("them", "me"), null),
    )

    fun choice(key: String, raw: JsonValue?): Coerced<String> = choiceText(key, textOf(raw))

    fun choiceText(key: String, raw: String?): Coerced<String> {
        val rule = rules[key] as? FieldRule.OneOf ?: throw IllegalArgumentException("没登记的取值规则：$key")
        val t = tidy(raw)
        if (t.isEmpty()) return Coerced(rule.fallback, fixed = false, defaulted = true)
        val hit = match(rule, t)
        return if (hit != null) {
            Coerced(hit, fixed = hit != raw?.trim())
        } else {
            Coerced(rule.fallback, fixed = true)
        }
    }

    fun whole(key: String, raw: JsonValue?): Coerced<Int> {
        val rule = rules[key] as? FieldRule.Whole ?: throw IllegalArgumentException("没登记的取值规则：$key")
        val n = numberOf(raw)
        if (n == null) return Coerced(rule.default, fixed = !isMissing(raw), defaulted = true)
        val clamped = n.coerceIn(rule.min.toDouble(), rule.max.toDouble())
        val v = Math.round(clamped).toInt()
        return Coerced(v, fixed = n != v.toDouble())
    }

    fun fraction(key: String, raw: JsonValue?): Coerced<Double> {
        val rule = rules[key] as? FieldRule.Fraction ?: throw IllegalArgumentException("没登记的取值规则：$key")
        val n = numberOf(raw)
        if (n == null) return Coerced(rule.default, fixed = !isMissing(raw), defaulted = true)
        val clamped = n.coerceIn(rule.min, rule.max)
        return Coerced(clamped, fixed = clamped != n)
    }

    fun yesNo(key: String, raw: JsonValue?): Coerced<Boolean> {
        val rule = rules[key] as? FieldRule.YesNo ?: throw IllegalArgumentException("没登记的取值规则：$key")
        val v: Boolean? = when (raw) {
            is JsonBool -> raw.value
            is JsonString -> when (raw.value.trim().lowercase()) {
                "true", "yes", "是" -> true
                "false", "no", "否" -> false
                else -> null
            }
            else -> null
        }
        if (v == null) return Coerced(rule.default, fixed = !isMissing(raw), defaulted = true)
        return Coerced(v, fixed = raw !is JsonBool)
    }

    private fun match(rule: FieldRule.OneOf, t: String): String? {
        rule.allowed.firstOrNull { it == t }?.let { return it }
        rule.allowed.firstOrNull { it.equals(t, ignoreCase = true) }?.let { return it }
        // 连字符、空格当成下划线再比一次（friends-part）
        val u = t.replace('-', '_').replace(' ', '_')
        rule.allowed.firstOrNull { it.equals(u, ignoreCase = true) }?.let { return it }
        return rule.aliases[t] ?: rule.aliases.entries.firstOrNull { it.key.equals(t, ignoreCase = true) }?.value
    }

    // 去掉两头的引号和空白，全角冒号换成半角（3：4）
    private fun tidy(raw: String?): String =
        (raw ?: "").trim().trim('"', '\'', '“', '”', '「', '」', '『', '』').trim().replace('：', ':')

    private fun textOf(raw: JsonValue?): String? = when (raw) {
        is JsonString -> raw.value
        is JsonNumber -> numberText(raw.value)
        is JsonBool -> raw.value.toString()
        else -> null
    }

    private fun numberOf(raw: JsonValue?): Double? {
        val n = when (raw) {
            is JsonNumber -> raw.value
            is JsonString -> raw.value.trim().toDoubleOrNull()
            else -> null
        }
        return if (n == null || n.isNaN() || n.isInfinite()) null else n
    }

    // 没写：整个字段不在，或是 null，或是空字符串
    private fun isMissing(raw: JsonValue?): Boolean =
        raw == null || raw is JsonNull || (raw is JsonString && raw.value.isBlank())
}
