package com.island.phone.ai.parse

// 聊天数组的统一入口：先清理、宽进地读，再逐项变成内部统一形式并核对。
// 对应《消息输出格式》第十部分和《07_输出格式总表》第三部分。纯文字进、结构出，不碰界面和数据库。
//
// 结果怎么看：
// · Ok，里面有消息：照常显示；
// · Ok，里面是空的：模型明明白白写了 []，是「看了不回」；
// · Failed：这一次请求失败（空回复、整段拒绝、整段解析失败、每一项都被丢掉），交给降级和重试。
//   空回复不当作「看了不回」。
object ChatArrayParser {

    fun parse(raw: String, ctx: ChatContext): ParseOutcome<List<ChatMessage>> {
        val reader = ChatItemReader(ctx)
        return when (val json = JsonReply.parse(raw)) {
            is ParseOutcome.Failed -> whenFailed(json, raw, reader)
            is ParseOutcome.Ok -> fromJson(json.value, json.rescued, reader)
        }
    }

    private fun whenFailed(
        json: ParseOutcome.Failed,
        raw: String,
        reader: ChatItemReader,
    ): ParseOutcome<List<ChatMessage>> {
        // 空回复、整段拒绝：这一次请求失败
        if (json.reason != FailReason.UNPARSEABLE) return json
        // 完全认不出是数组：整段当一条文字消息（群聊认不出是谁说的，不收）
        val whole = reader.readWholeText(ReplyCleaner.clean(raw))
            ?: return ParseOutcome.Failed(FailReason.UNPARSEABLE, "认不出是数组，也没法当一条文字")
        return ParseOutcome.Ok(listOf(whole), rescued = true)
    }

    private fun fromJson(
        parsed: ParsedJson,
        rescued: Boolean,
        reader: ChatItemReader,
    ): ParseOutcome<List<ChatMessage>> {
        val items = ShapeFix.asItems(parsed.values, listOf("messages", "list"))
            ?: return ParseOutcome.Failed(FailReason.UNPARSEABLE, "认出了结构，但不是消息")
        // 明明白白写的 []：看了不回
        if (items.isEmpty()) return ParseOutcome.Ok(emptyList(), rescued)

        val out = ArrayList<ChatMessage>()
        var dropped = 0
        for (item in items) {
            val m = reader.read(item)
            if (m == null) dropped++ else out.add(m)
        }
        // 写了东西，但每一项都被丢掉（比如全是替{{user}}发的）：不是「看了不回」，当失败
        if (out.isEmpty()) {
            return ParseOutcome.Failed(FailReason.INVALID, "每一项都被丢掉了")
        }
        return ParseOutcome.Ok(out, rescued = rescued || reader.fixed, dropped = dropped)
    }
}
