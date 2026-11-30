package com.island.phone.app.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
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
    // 字体大小：在系统字体大小的基础上再乘一个倍数，只影响文字，不影响界面大小
    val baseDensity = LocalDensity.current
    val density = remember(baseDensity, state.fontScale) {
        Density(baseDensity.density, baseDensity.fontScale * state.fontScale)
    }
    CompositionLocalProvider(
        LocalFontFamilyResolver provides resolver,
        LocalDensity provides density,
        LocalAppearance provides state,
        content = content,
    )
}
