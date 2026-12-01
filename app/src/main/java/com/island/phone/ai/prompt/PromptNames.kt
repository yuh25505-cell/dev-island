package com.island.phone.ai.prompt

// 这一次拼提示词用的名字。group 为真表示群聊
data class PromptContext(
    val charName: String,
    val userName: String,
    val group: Boolean = false,
)

// 把提示词里的 {{char}}、{{Char}}、{{user}}、{{User}} 换成真实名字
// 群聊是一次请求写完整个群：条目正文里的 {{char}} 换成「群里的每个人」，条目标题里的换成「他们」
object PromptNames {
    const val GROUP_EVERYONE = "群里的每个人"
    const val GROUP_THEY = "他们"

    // 名字没填时的兜底，保证不会把 {{char}} 原样发给模型
    private const val FALLBACK_CHAR = "角色"
    private const val FALLBACK_USER = "用户"

    private val TOKEN = Regex("""\{\{\s*(char|user)\s*\}\}""", RegexOption.IGNORE_CASE)

    fun apply(text: String, context: PromptContext): String = replace(text, context, GROUP_EVERYONE)

    fun applyTitle(title: String, context: PromptContext): String = replace(title, context, GROUP_THEY)

    private fun replace(text: String, context: PromptContext, groupWord: String): String {
        if (!text.contains("{{")) return text
        val charName = if (context.group) groupWord else context.charName.trim().ifEmpty { FALLBACK_CHAR }
        val userName = context.userName.trim().ifEmpty { FALLBACK_USER }
        return TOKEN.replace(text) { m ->
            if (m.groupValues[1].equals("char", ignoreCase = true)) charName else userName
        }
    }
}
