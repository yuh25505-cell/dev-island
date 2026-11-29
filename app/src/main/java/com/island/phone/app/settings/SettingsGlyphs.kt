package com.island.phone.app.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.ApiKind

// 设置首页每个 API 功能前面的图标和颜色
fun ApiKind.settingsGlyph(): SettingsGlyph = when (this) {
    ApiKind.CHAT -> SettingsGlyph.CHAT
    ApiKind.MEMORY -> SettingsGlyph.MEMORY
    ApiKind.VISION -> SettingsGlyph.VISION
    ApiKind.VECTOR -> SettingsGlyph.VECTOR
    ApiKind.RERANK -> SettingsGlyph.RERANK
    ApiKind.MINIMAX -> SettingsGlyph.WAVE
    ApiKind.FISH -> SettingsGlyph.SPEAKER
    ApiKind.STT -> SettingsGlyph.MIC
    ApiKind.IMAGE -> SettingsGlyph.PICTURE
}

@Composable
fun ApiKind.settingsTint(): Color {
    val colors = IslandTheme.colors
    return when (this) {
        ApiKind.CHAT -> colors.green
        ApiKind.MEMORY -> colors.orange
        ApiKind.VISION -> colors.purple
        ApiKind.VECTOR -> colors.indigo
        ApiKind.RERANK -> colors.teal
        ApiKind.MINIMAX -> colors.pink
        ApiKind.FISH -> colors.accent
        ApiKind.STT -> colors.gray
        ApiKind.IMAGE -> colors.yellow
    }
}
