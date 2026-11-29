package com.island.phone.net

// 把用户填的接口地址补成真正能聊天的完整地址
// 只填域名、或者只填到 /v1 这种「前半截」时自动补全；已经是完整聊天地址的原样使用
internal fun completeChatUrl(format: ApiFormat, raw: String): String {
    val text = raw.trim()
    if (text.isEmpty() || format == ApiFormat.GEMINI) return text

    val withScheme = if (text.contains("://")) text else "https://$text"
    val query = withScheme.substringAfter('?', "")
    val base = withScheme.substringBefore('?').trimEnd('/')
    val schemeEnd = base.indexOf("://") + 3
    val pathStart = base.indexOf('/', schemeEnd).let { if (it < 0) base.length else it }
    val path = base.substring(pathStart)

    val full = when (format) {
        ApiFormat.OPENAI -> when {
            path.endsWith("/chat/completions") || path.endsWith("/completions") -> base
            path.isEmpty() -> "$base/v1/chat/completions"
            VERSION_TAIL.containsMatchIn(path) -> "$base/chat/completions"
            else -> base
        }
        ApiFormat.CLAUDE -> when {
            path.endsWith("/messages") -> base
            path.isEmpty() -> "$base/v1/messages"
            VERSION_TAIL.containsMatchIn(path) -> "$base/messages"
            else -> base
        }
        ApiFormat.GEMINI -> base
    }
    return if (query.isEmpty()) full else "$full?$query"
}

private val VERSION_TAIL = Regex("/v\\d+(beta)?$")
