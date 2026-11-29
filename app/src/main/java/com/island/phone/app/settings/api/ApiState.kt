package com.island.phone.app.settings.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import com.island.phone.data.settings.ApiBinding
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.ApiPreset
import com.island.phone.data.settings.ApiStore
import com.island.phone.net.ApiFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@Composable
fun rememberApiPresets(store: ApiStore): State<List<ApiPreset>> =
    store.presets.collectAsState(initial = remember { runBlocking { store.presets.first() } })

@Composable
fun rememberApiBindings(store: ApiStore): State<Map<ApiKind, ApiBinding>> =
    store.bindings.collectAsState(initial = remember { runBlocking { store.bindings.first() } })

fun shortText(text: String, max: Int = 10): String =
    if (text.length > max) text.take(max) + "…" else text

fun presetTitle(preset: ApiPreset): String = preset.name.ifBlank { "未命名" }

fun formatLabel(format: ApiFormat): String = when (format) {
    ApiFormat.OPENAI -> "OpenAI 兼容"
    ApiFormat.CLAUDE -> "Claude"
    ApiFormat.GEMINI -> "Gemini"
}
