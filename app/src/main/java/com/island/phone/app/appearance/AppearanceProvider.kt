package com.island.phone.app.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import com.island.phone.data.files.AppearanceFonts
import com.island.phone.data.settings.AppearanceState
import com.island.phone.data.settings.AppearanceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

val LocalAppearance = compositionLocalOf { AppearanceState() }

// 没有指定字体的文字，统一换成用户选的字体
private class SwapResolver(
    private val base: FontFamily.Resolver,
    private val family: FontFamily,
) : FontFamily.Resolver {
    override suspend fun preload(fontFamily: FontFamily) {
        base.preload(fontFamily)
    }

    override fun resolve(
        fontFamily: FontFamily?,
        fontWeight: FontWeight,
        fontStyle: FontStyle,
        fontSynthesis: FontSynthesis,
    ): State<Any> {
        val use = if (fontFamily == null || fontFamily == FontFamily.Default) family else fontFamily
        return base.resolve(use, fontWeight, fontStyle, fontSynthesis)
    }
}

@Composable
fun AppearanceProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember { AppearanceStore(context) }
    val state by store.state.collectAsState(initial = remember { runBlocking { store.state.first() } })
    val base = LocalFontFamilyResolver.current
    val family = remember(state.fontPath, state.emojiFontPath) {
        AppearanceFonts.familyOf(state.fontPath, state.emojiFontPath)
    }
    val resolver: FontFamily.Resolver = remember(base, family) {
        if (family == null) base else SwapResolver(base, family)
    }
    CompositionLocalProvider(
        LocalAppearance provides state,
        LocalFontFamilyResolver provides resolver,
        content = content,
    )
}
