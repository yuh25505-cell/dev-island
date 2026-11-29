package com.island.phone.app.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.island.phone.data.files.AppearanceFonts
import com.island.phone.data.settings.AppearanceState
import com.island.phone.data.settings.AppearanceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

val LocalAppearance = compositionLocalOf { AppearanceState() }

@Composable
fun AppearanceProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember { AppearanceStore(context) }
    val initial = remember { runBlocking { store.state.first() } }
    // 先把默认字体换好，再显示任何文字
    remember { AppearanceFonts.applyDefault(initial.fontPath, initial.emojiFontPath) }
    val state by store.state.collectAsState(initial = initial)
    CompositionLocalProvider(LocalAppearance provides state, content = content)
}
