package com.island.phone.ai.prompt

// 用户在某个 App 设置里填的「最少」「最多」字数，都不填就是空
data class WordLimit(val min: Int? = null, val max: Int? = null)

// 提示词正文里的字数变量。字数不放在预设里，由各 App 自己的设置保存，拼装时按变量去取。
// id 是保存时用的名字，token 是写在提示词里的 {{变量名}}，subject 是展开成整句话时的开头
enum class WordVar(val id: String, val token: String, val subject: String, val app: String) {
    ENCOUNTER("encounter", "相遇字数", "字数", "相遇"),
    ENCOUNTER_SUMMARY("encounter_summary", "相遇总结字数", "总结字数", "相遇"),
    DREAM_ROUND("dream_round", "栖迟每轮字数", "每一轮正文的字数", "栖迟"),
    DREAM_WAKE("dream_wake", "栖迟醒来字数", "醒来那一段的字数", "栖迟"),
    IF_CHAPTER("if_chapter", "if线每章字数", "每一章的字数", "栖迟"),
    THEATER("theater", "小剧场字数", "字数", "栖迟"),
    NOVEL_CHAPTER("novel_chapter", "文学城每章字数", "每一章的字数", "文学城"),
    DIARY("diary", "日记字数", "字数", "情侣空间"),
}

object PromptVariables {

    // 两个都填：字数在 X 到 Y 字之间。只填一个：不少于 / 不超过。都不填：空
    fun sentence(variable: WordVar, limit: WordLimit?): String {
        val a = limit?.min?.takeIf { it > 0 }
        val b = limit?.max?.takeIf { it > 0 }
        return when {
            a != null && b != null -> "${variable.subject}在${minOf(a, b)}到${maxOf(a, b)}字之间。"
            a != null -> "${variable.subject}不少于${a}字。"
            b != null -> "${variable.subject}不超过${b}字。"
            else -> ""
        }
    }

    // 把正文里的字数变量换成整句话。展开成空时，只剩变量的那一行整行去掉，整句消失
    fun expand(text: String, limits: Map<String, WordLimit>): String {
        if (!text.contains("{{")) return text
        val out = ArrayList<String>()
        for (line in text.split("\n")) {
            var current = line
            var touched = false
            for (v in WordVar.values()) {
                val token = "{{" + v.token + "}}"
                if (current.contains(token)) {
                    current = current.replace(token, sentence(v, limits[v.id]))
                    touched = true
                }
            }
            if (touched && current.isBlank()) continue
            out.add(current)
        }
        return out.joinToString("\n")
    }
}
