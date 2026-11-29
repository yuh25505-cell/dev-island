package com.island.phone.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

// 有 GID 时，把 GroupId 接到地址后面（MiniMax 语音需要）
internal fun withGroupId(url: String, groupId: String): String {
    val id = groupId.trim()
    if (id.isEmpty() || url.isEmpty()) return url
    val joiner = if (url.contains('?')) "&" else "?"
    return url + joiner + "GroupId=" + URLEncoder.encode(id, "UTF-8")
}

// 给不是聊天的接口（向量、重排、语音、生图）做简单连通检查：只看服务器能不能连上、密钥有没有被拒绝
object ApiProbe {

    // endpoint 是这个功能自己的路径（比如 /embeddings），地址只填域名或 /v1 时用它补全
    suspend fun probe(config: ApiConfig, endpoint: String = ""): ApiException? = withContext(Dispatchers.IO) {
        val headers = when (config.format) {
            ApiFormat.OPENAI -> mapOf("Authorization" to "Bearer ${config.apiKey}")
            ApiFormat.CLAUDE -> mapOf("x-api-key" to config.apiKey, "anthropic-version" to "2023-06-01")
            ApiFormat.GEMINI -> mapOf("x-goog-api-key" to config.apiKey)
        } + config.extraHeaders

        val request = try {
            val url = withGroupId(completeEndpointUrl(config.baseUrl, endpoint), config.groupId)
            buildPost(url, JSONObject(), headers)
        } catch (e: IllegalArgumentException) {
            return@withContext ApiException(ApiErrorKind.BAD_URL, null, "接口地址不正确")
        }

        val client = HttpClients.shared.newBuilder()
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    null
                } else {
                    val kind = kindForStatus(response.code)
                    if (kind == ApiErrorKind.BAD_REQUEST || kind == ApiErrorKind.RATE_LIMIT) {
                        null
                    } else {
                        val raw = runCatching { response.body?.string().orEmpty().take(2000) }.getOrDefault("")
                        ApiException(kind, response.code, extractErrorMessage(raw) ?: response.message)
                    }
                }
            }
        } catch (e: IOException) {
            when (e) {
                is SocketTimeoutException -> ApiException(ApiErrorKind.TIMEOUT, null, "连接超时")
                is UnknownHostException -> ApiException(ApiErrorKind.NETWORK, null, "找不到服务器，请检查网络或接口地址")
                else -> ApiException(ApiErrorKind.NETWORK, null, e.message ?: "网络中断")
            }
        }
    }
}
