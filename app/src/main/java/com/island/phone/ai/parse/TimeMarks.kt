package com.island.phone.ai.parse

// 模型有时会在回复开头自己写时间（日期、钟点）。时间由软件给，模型写的一律去掉。
// 对应《消息输出格式》第十部分第 8 条。只去开头的，不动正文里的日期。
object TimeMarks {
    // 带括号的日期（可带钟点）：[2026-12-03 14:20]
    private val bracketedDate = Regex(
        """^\s*[\[【(（]\s*\d{4}[-/.年]\d{1,2}[-/.月]\d{1,2}日?(?:[ T]*\d{1,2}[:：]\d{2}(?:[:：]\d{2})?)?\s*[\]】)）]\s*""",
    )

    // 没括号的日期加钟点：2026-12-03 14:20。只有日期没有钟点的不动，免得把「2024年5月1日是我们认识的日子」删掉
    private val plainDateTime = Regex(
        """^\s*\d{4}[-/.年]\d{1,2}[-/.月]\d{1,2}日?[ T]+\d{1,2}[:：]\d{2}(?:[:：]\d{2})?\s*""",
    )

    // 只有钟点，一定要带括号：[14:20]
    private val bracketedTime = Regex(
        """^\s*[\[【(（]\s*\d{1,2}[:：]\d{2}(?:[:：]\d{2})?\s*[\]】)）]\s*""",
    )

    fun strip(text: String): String {
        var t = text
        for (round in 0 until 3) {
            val before = t
            t = bracketedDate.replace(t, "")
            t = plainDateTime.replace(t, "")
            t = bracketedTime.replace(t, "")
            if (t == before) break
        }
        return t
    }
}
