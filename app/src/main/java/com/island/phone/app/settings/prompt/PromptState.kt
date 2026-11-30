package com.island.phone.app.settings.prompt

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import com.island.phone.ai.prompt.PromptPreset
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.PromptStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@Composable
fun rememberPromptPresets(store: PromptStore): State<List<PromptPreset>> =
    store.presets.collectAsState(initial = remember { runBlocking { store.presets.first() } })

@Composable
fun rememberPromptSelection(store: PromptStore): State<Map<ApiKind, String>> =
    store.selection.collectAsState(initial = remember { runBlocking { store.selection.first() } })
