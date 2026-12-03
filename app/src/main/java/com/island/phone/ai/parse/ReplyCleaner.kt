package com.island.phone.ai.parse

// 解析前的清理：丢掉思考过程、去掉代码块标记和外面包的标签，认出整段拒绝。
// 对应《07_输出格式总表》第三部分第 2 节的第 2、8 条。
object ReplyCleaner {
    private val thinkBlock = Regex(
        "<(think|thinking|reasoning|thought)>[\\s\\S]*?</\\1>",
        RegexOption.IGNORE_CASE,
    )

    // 只有开头没有结尾的思考：从标签到最后整段丢掉
    private val thinkUnclosed = Regex(
        "<(think|thinking|reasoning|thought)>[\\s\\S]*$",
        RegexOption.IGNORE_CASE,
    )

    private val fence = Regex("```[A-Za-z0-9_-]*")

    // 常见的外包标签，只取里面的内容
    private val wrapperTag = Regex(
        "</?(answer|output|response|result|results|json|reply|final|final_answer|content|data)>",
        RegexOption.IGNORE_CASE,
    )

    // 比较明确的拒绝或道歉说法。写得保守一些，免得把角色正常说的话当成拒绝
    private val refusalMarks = listOf(
        "作为ai", "作为 ai", "作为一个ai", "作为一个 ai", "作为人工智能", "作为一个人工智能", "作为语言模型",
        "as an ai", "as a language model", "i cannot assist", "i can't assist",
        "i cannot help with", "i can't help with", "i'm sorry, but", "i am sorry, but",
        "抱歉，我无法", "抱歉,我无法", "对不起，我无法", "对不起,我无法", "很抱歉，我",
        "我无法协助", "我无法满足", "我不能协助", "无法完成这个请求", "无法回应这个请求", "不能满足你的请求",
    )

    fun clean(raw: String): String {
        var t = raw.replace("﻿", "")
        t = thinkBlock.replace(t, "")
        t = thinkUnclosed.replace(t, "")
        t = fence.replace(t, "")
        t = wrapperTag.replace(t, "")
        return t.trim()
    }

    // 整段明显是拒绝或道歉
    fun looksLikeRefusal(text: String): Boolean {
        val t = text.trim().lowercase()
        if (t.isEmpty() || t.length > 400) return false
        return refusalMarks.any { t.contains(it) }
    }
}
