package com.island.phone.ai.prompt

// 模型回复回来以后，软件自动把模型自己写的时间标记去掉（时间由手机界面显示，不该出现在气泡里）
// 聊天数组里的每一条文字、相遇和栖迟的正文，拿到回复后都先走这里
//
// 只去掉「一眼就是时间标记」的写法，避免误伤正常的话：
// · 方括号、圆括号里整个都是日期时间，如 [23:40]、【11-30 周一 23:40】、（周一 23:40）
// · 单独的 [时间]、【日期】
// · 开头是「完整年月日加时间」或「日期加星期加时间」，如 2026-11-30 23:40、11-30 周一 23:40
// 像「12-25 20:00 聚餐」「周六 19:00 吃饭」这种可能是正常内容的，不去
object PromptReplyCleaner {
    private const val TIME = """\d{1,2}[:：]\d{2}(?:[:：]\d{2})?"""
    private const val FULL_DATE = """\d{4}[-/.年]\d{1,2}[-/.月]\d{1,2}日?"""
    private const val DATE = """(?:\d{4}[-/.年]\d{1,2}[-/.月]\d{1,2}日?|\d{1,2}[-/.月]\d{1,2}日?)"""
    private const val WEEK = """(?:周|星期|礼拜)[一二三四五六日天]"""
    private const val PART = """(?:凌晨|清晨|早上|上午|中午|下午|傍晚|晚上|夜里|深夜)?"""
    private const val SEP = """[ \t]*[｜|]?[ \t]*"""

    // 括号里整个都是日期时间（里面至少有一个数字）
    private val BRACKET = Regex(
        """^[ \t]*[\[【(（](?=[^\]】)）\n]*\d)\s*(?:时间[:：]?\s*)?(?:$DATE\s*)?(?:$WEEK\s*)?(?:$PART\s*$TIME)?\s*[\]】)）]$SEP""",
    )

    // 单独的「时间」「日期」标签
    private val LABEL = Regex("""^[ \t]*[\[【]\s*(?:时间|日期|时刻)\s*[\]】]$SEP""")

    // 没有括号，但写全了的
    private val PLAIN = Regex(
        """^[ \t]*(?:(?:$FULL_DATE)\s*(?:$WEEK\s*)?|(?:$DATE)\s*$WEEK\s*)$PART\s*$TIME$SEP""",
    )

    private val RULES = listOf(BRACKET, LABEL, PLAIN)

    // 每一行开头的时间标记都去掉。整行只有标记的，这一行直接去掉
    fun stripTimeMarks(text: String): String {
        if (text.isEmpty()) return text
        val out = ArrayList<String>()
        for (line in text.split("\n")) {
            val cleaned = stripLine(line)
            if (cleaned.isBlank() && line.isNotBlank()) continue
            out.add(cleaned)
        }
        return out.joinToString("\n")
    }

    // 一行开头最多去两层（偶尔模型会写两段标记）
    private fun stripLine(line: String): String {
        var current = line
        repeat(2) { current = removeOne(current) }
        return current
    }

    private fun removeOne(line: String): String {
        for (rule in RULES) {
            val m = rule.find(line) ?: continue
            if (m.range.first == 0 && m.value.isNotEmpty()) return line.substring(m.value.length)
        }
        return line
    }
}
