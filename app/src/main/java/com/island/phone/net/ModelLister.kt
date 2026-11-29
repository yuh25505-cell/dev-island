package com.island.phone.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class ModelListResult(val models: List<String>, val error: ApiException?)

// 从接口地址里推出「模型列表」的地址，再把能用的模型拉下来
object ModelLister {

    suspend fun fetch(format: ApiFormat, baseUrl: String, apiKey: String): ModelListResult =
        withContext(Dispatchers.IO) {
            val headers = when (format) {
                ApiFormat.OPENAI -> mapOf("Authorization" to "Bearer $apiKey")
                ApiFormat.CLAUDE -> mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")
                ApiFormat.GEMINI -> mapOf("x-goog-api-key" to apiKey)
            }
            val suffix = when (format) {
                ApiFormat.CLAUDE -> "?limit=1000"
                ApiFormat.GEMINI -> "?pageSize=1000"
                ApiFormat.OPENAI -> ""
            }
            val request = try {
                val builder = Request.Builder().url(modelsUrl(format, baseUrl) + suffix).get()
                headers.forEach { (k, v) -> builder.header(k, v) }
                builder.build()
            } catch (e: IllegalArgumentException) {
                return@withContext ModelListResult(emptyList(), ApiException(ApiErrorKind.BAD_URL, null, "接口地址不正确"))
            }

            val client = HttpClients.shared.newBuilder()
                .readTimeout(20, TimeUnit.SECONDS)
                .callTimeout(25, TimeUnit.SECONDS)
                .build()

            try {
                client.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val message = extractErrorMessage(body.take(2000)) ?: resp.message
                        ModelListResult(emptyList(), ApiException(kindForStatus(resp.code), resp.code, message))
                    } else {
                        parse(body)
                    }
                }
            } catch (e: IOException) {
                val error = when (e) {
                    is SocketTimeoutException -> ApiException(ApiErrorKind.TIMEOUT, null, "连接超时")
                    is UnknownHostException ->
                        ApiException(ApiErrorKind.NETWORK, null, "找不到服务器，请检查网络或接口地址")
                    else -> ApiException(ApiErrorKind.NETWORK, null, e.message ?: "网络中断")
                }
                ModelListResult(emptyList(), error)
            }
        }

    private fun parse(body: String): ModelListResult {
        val names = runCatching {
            val text = body.trim()
            val array = if (text.startsWith("[")) {
                JSONArray(text)
            } else {
                val o = JSONObject(text)
                o.optJSONArray("data") ?: o.optJSONArray("models") ?: JSONArray()
            }
            (0 until array.length()).mapNotNull { i ->
                val raw = when (val item = array.opt(i)) {
                    is String -> item
                    is JSONObject -> item.optString("id").ifBlank { item.optString("name") }
                    else -> ""
                }
                raw.removePrefix("models/").ifBlank { null }
            }
        }.getOrNull()
        return if (names == null) {
            ModelListResult(emptyList(), ApiException(ApiErrorKind.PARSE, null, "服务返回的内容看不懂"))
        } else {
            ModelListResult(names.distinct().sorted(), null)
        }
    }

    private fun modelsUrl(format: ApiFormat, raw: String): String {
        val text = raw.trim()
        val withScheme = if (text.contains("://")) text else "https://$text"
        val base = withScheme.substringBefore("?").trimEnd('/')
        val schemeEnd = base.indexOf("://").let { if (it >= 0) it + 3 else 0 }
        val pathStart = base.indexOf('/', schemeEnd).let { if (it < 0) base.length else it }
        val host = base.substring(0, pathStart)
        val path = base.substring(pathStart)
        val markers = if (format == ApiFormat.GEMINI) listOf("/v1beta", "/v1") else listOf("/v1")
        for (m in markers) {
            val i = path.indexOf(m)
            if (i < 0) continue
            val end = i + m.length
            if (end == path.length || path[end] == '/') {
                return host + path.substring(0, end) + "/models"
            }
        }
        if (path.isEmpty()) {
            return host + (if (format == ApiFormat.GEMINI) "/v1beta" else "/v1") + "/models"
        }
        return "$base/models"
    }
}
