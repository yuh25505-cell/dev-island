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

// 所有没有写明字体的文字，在这里直接换成用户选的字体，不再依赖系统默认字体的缓存
private class FontSwapResolver(
    private val base: FontFamily.Resolver,
    private val textPath: String,
    private val emojiPath: String,
) : FontFamily.Resolver {
    override suspend fun preload(fontFamily: FontFamily) = base.preload(fontFamily)

    override fun resolve(
        fontFamily: FontFamily?,
        fontWeight: FontWeight,
        fontStyle: FontStyle,
        fontSynthesis: FontSynthesis,
    ): State<Any> {
        var family = fontFamily
        if ((family == null || family == FontFamily.Default) && (textPath.isNotBlank() || emojiPath.isNotBlank())) {
            family = AppearanceFonts.composeFamily(textPath, emojiPath, fontWeight.weight >= 600) ?: family
        }
        return base.resolve(family, fontWeight, fontStyle, fontSynthesis)
    }
}

@Composable
fun AppearanceProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember { AppearanceStore(context) }
    val initial = remember { runBlocking { store.state.first() } }
    val state by store.state.collectAsState(initial = initial)
    val base = LocalFontFamilyResolver.current
    val textPath = state.fontPath
    val emojiPath = state.emojiFontPath
    val resolver = remember(base, textPath, emojiPath) {
        AppearanceFonts.applyDefault(textPath, emojiPath)
        FontSwapResolver(base, textPath, emojiPath)
    }
    CompositionLocalProvider(
        LocalFontFamilyResolver provides resolver,
        LocalAppearance provides state,
        content = content,
    )
}
