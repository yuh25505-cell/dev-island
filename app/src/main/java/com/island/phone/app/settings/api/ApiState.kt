package com.island.phone.app.settings.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import com.island.phone.data.settings.ApiBinding
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.ApiKindConfig
import com.island.phone.data.settings.ApiPreset
import com.island.phone.data.settings.ApiStore
import com.island.phone.net.ApiErrorKind
import com.island.phone.net.ApiException
import com.island.phone.net.ApiFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@Composable
fun rememberApiPresets(store: ApiStore): State<List<ApiPreset>> =
    store.presets.collectAsState(initial = remember { runBlocking { store.presets.first() } })

@Composable
fun rememberApiBindings(store: ApiStore): State<Map<ApiKind, ApiBinding>> =
    store.bindings.collectAsState(initial = remember { runBlocking { store.bindings.first() } })

@Composable
fun rememberApiKindConfigs(store: ApiStore): State<Map<ApiKind, ApiKindConfig>> =
    store.kindConfigs.collectAsState(initial = remember { runBlocking { store.kindConfigs.first() } })

fun shortText(text: String, max: Int = 10): String =
    if (text.length > max) text.take(max) + "…" else text

fun presetTitle(preset: ApiPreset): String = preset.name.ifBlank { "未命名" }

fun formatLabel(format: ApiFormat): String = when (format) {
    ApiFormat.OPENAI -> "OpenAI 兼容"
    ApiFormat.CLAUDE -> "Claude"
    ApiFormat.GEMINI -> "Gemini"
}

fun describeApiError(e: ApiException): String {
    val head = when (e.kind) {
        ApiErrorKind.AUTH -> "密钥不对或没有权限"
        ApiErrorKind.BAD_URL -> "接口地址不对"
        ApiErrorKind.TIMEOUT -> "连接超时"
        ApiErrorKind.NETWORK -> "网络有问题"
        ApiErrorKind.RATE_LIMIT -> "请求太频繁"
        ApiErrorKind.SERVER -> "服务器出错了"
        ApiErrorKind.BAD_REQUEST -> "请求被拒绝，可能是模型名不对"
        ApiErrorKind.PARSE -> "服务返回的内容看不懂"
        ApiErrorKind.EMPTY -> "没有返回内容"
    }
    val detail = e.message.orEmpty().take(120)
    return if (detail.isBlank() || detail == head) head else "$head\n$detail"
}
