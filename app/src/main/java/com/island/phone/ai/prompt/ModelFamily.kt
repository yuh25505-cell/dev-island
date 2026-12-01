package com.island.phone.ai.prompt

import com.island.phone.net.ApiFormat

// 用户选的是哪一家的模型。「模型微调」按它自动挑对应的一段，认不出来就用「通用」
// marker 是微调正文里每一段前面「◆ 名字 ◆」的名字
enum class ModelFamily(val marker: String) {
    CLAUDE("Claude"),
    GPT("GPT"),
    GEMINI("Gemini"),
    DEEPSEEK("DeepSeek"),
    GLM("GLM"),
    GENERIC("通用"),
    ;

    companion object {
        private val GPT_O_SERIES = Regex("""(^|[^a-z0-9])o[134](-|$)""")

        // 先看模型名字（中转站换了接口格式，名字还是准的）；名字认不出，再看接口格式；还认不出就是通用
        fun detect(format: ApiFormat, model: String): ModelFamily {
            val name = model.trim().lowercase()
            return when {
                name.contains("claude") -> CLAUDE
                name.contains("gemini") -> GEMINI
                name.contains("deepseek") -> DEEPSEEK
                name.contains("glm") -> GLM
                name.contains("gpt") || GPT_O_SERIES.containsMatchIn(name) -> GPT
                else -> when (format) {
                    ApiFormat.CLAUDE -> CLAUDE
                    ApiFormat.GEMINI -> GEMINI
                    ApiFormat.OPENAI -> GENERIC
                }
            }
        }
    }
}

// 把「模型微调」那一条的文字按段拆开，只挑当前模型的那一段
object ModelTuning {
    private val HEADER = Regex("""◆\s*(.+?)\s*◆""")

    private class Split(val common: String, val sections: Map<String, String>)

    private fun split(text: String): Split {
        val known = ModelFamily.values().map { it.marker }.toSet()
        val common = StringBuilder()
        val sections = LinkedHashMap<String, StringBuilder>()
        var current: StringBuilder? = null
        for (line in text.split("\n")) {
            val name = HEADER.matchEntire(line.trim())?.groupValues?.get(1)
            if (name != null && name in known) {
                current = sections.getOrPut(name) { StringBuilder() }
                continue
            }
            val target = current ?: common
            target.append(line).append('\n')
        }
        return Split(common.toString().trim(), sections.mapValues { it.value.toString().trim() })
    }

    // 要发给模型的那一段。整条里没有任何「◆ 名字 ◆」，就整条原样发
    fun pick(text: String, family: ModelFamily): String {
        val s = split(text)
        if (s.sections.isEmpty()) return text
        val body = s.sections[family.marker] ?: s.sections[ModelFamily.GENERIC.marker] ?: ""
        return listOf(s.common, body).filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    // 页面上显示的字数：因为不知道会用哪一家，按最长的那一段算
    fun longestChars(text: String): Int {
        val s = split(text)
        if (s.sections.isEmpty()) return text.trim().length
        val longest = s.sections.values.maxOfOrNull { it.length } ?: 0
        return s.common.length + longest
    }
}
