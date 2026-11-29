package com.island.phone.net

private val VERSION_TAIL = Regex("/v\\d+(beta)?$")

private class UrlParts(val base: String, val path: String, val query: String)

private fun splitUrl(text: String): UrlParts {
    val withScheme = if (text.contains("://")) text else "https://$text"
    val query = withScheme.substringAfter('?', "")
    val base = withScheme.substringBefore('?').trimEnd('/')
    val schemeEnd = base.indexOf("://") + 3
    val pathStart = base.indexOf('/', schemeEnd).let { if (it < 0) base.length else it }
    return UrlParts(base, base.substring(pathStart), query)
}

private fun withQuery(full: String, query: String): String =
    if (query.isEmpty()) full else "$full?$query"

// 通用补全：所有功能（聊天、向量、重排、语音、生图）都用这一套规则
// 只填域名 → 补 /v1 + 功能路径；填到 /v1、/v4、/openai 这种「前半截」→ 补功能路径；
// 已经带着功能路径、或是自己写的特殊路径 → 原样使用
internal fun completeEndpointUrl(raw: String, endpoint: String): String {
    val text = raw.trim()
    if (text.isEmpty() || endpoint.isEmpty()) return text
    val p = splitUrl(text)
    val full = when {
        p.path.endsWith(endpoint) -> p.base
        p.path.isEmpty() -> "${p.base}/v1$endpoint"
        VERSION_TAIL.containsMatchIn(p.path) || p.path.endsWith("/openai") -> p.base + endpoint
        else -> p.base
    }
    return withQuery(full, p.query)
}

// 聊天类请求：按格式补全。Gemini 的地址里要带模型名和调用方式，也一起补上
internal fun completeChatUrl(
    format: ApiFormat,
    raw: String,
    model: String = "",
    stream: Boolean = false,
): String = when (format) {
    ApiFormat.OPENAI -> completeEndpointUrl(raw, "/chat/completions")
    ApiFormat.CLAUDE -> completeEndpointUrl(raw, "/messages")
    ApiFormat.GEMINI -> completeGeminiUrl(raw, model, stream)
}

private fun completeGeminiUrl(raw: String, model: String, stream: Boolean): String {
    val text = raw.trim()
    if (text.isEmpty()) return text
    if (text.contains(":generateContent") || text.contains(":streamGenerateContent")) return text
    val name = model.trim().removePrefix("models/")
    if (name.isEmpty()) return text

    val p = splitUrl(text)
    val method = if (stream) "streamGenerateContent" else "generateContent"
    val full = when {
        p.path.isEmpty() -> "${p.base}/v1beta/models/$name:$method"
        p.path.endsWith("/models") -> "${p.base}/$name:$method"
        VERSION_TAIL.containsMatchIn(p.path) -> "${p.base}/models/$name:$method"
        p.path.contains("/models/") -> "${p.base}:$method"
        else -> return text
    }
    val query = if (p.query.isEmpty() && stream) "alt=sse" else p.query
    return withQuery(full, query)
}
