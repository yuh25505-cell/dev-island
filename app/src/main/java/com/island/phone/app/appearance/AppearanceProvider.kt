package com.island.phone.app.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.createFontFamilyResolver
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
    val state by store.state.collectAsState(initial = initial)
    val textPath = state.fontPath
    val emojiPath = state.emojiFontPath
    val started = remember { booleanArrayOf(false) }
    // 字体或表情字体一变：换默认字体、清掉旧字体缓存、换一个新的字体解析器，所有文字当场刷新，不用重启
    val resolver = remember(textPath, emojiPath) {
        AppearanceFonts.applyDefault(textPath, emojiPath)
        val fresh = createFontFamilyResolver(context)
        if (started[0]) AppearanceFonts.flushComposeCache(fresh)
        started[0] = true
        fresh
    }
    CompositionLocalProvider(
        LocalFontFamilyResolver provides resolver,
        LocalAppearance provides state,
        content = content,
    )
}
