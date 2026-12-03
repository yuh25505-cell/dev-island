package com.island.phone.ai.parse

// JSON 类回复的统一入口：先清理，再宽进地读。
// 空回复、整段拒绝、认不出结构，都当作这一次请求失败，交给降级和重试去处理，不当成「没有结果」。
object JsonReply {
    fun parse(raw: String): ParseOutcome<ParsedJson> {
        val cleaned = ReplyCleaner.clean(raw)
        if (cleaned.isBlank()) return ParseOutcome.Failed(FailReason.EMPTY)
        val parsed = LenientJson.parse(cleaned)
        if (parsed == null) {
            return if (ReplyCleaner.looksLikeRefusal(cleaned)) {
                ParseOutcome.Failed(FailReason.REFUSAL)
            } else {
                ParseOutcome.Failed(FailReason.UNPARSEABLE)
            }
        }
        // 清理时去掉过东西，也算靠容错救回
        val rescued = parsed.repaired || cleaned != raw.trim()
        return ParseOutcome.Ok(parsed, rescued)
    }
}
