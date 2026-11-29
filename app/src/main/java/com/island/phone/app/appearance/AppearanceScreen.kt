package com.island.phone.app.appearance

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.island.phone.R
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGlyph
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.core.theme.IslandTheme
import com.island.phone.core.theme.ThemeMode
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.SheetAction

@Composable
fun AppearanceScreen(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenIcons: () -> Unit,
    onOpenFonts: () -> Unit,
    onOpenEmojiFonts: () -> Unit,
) {
    val colors = IslandTheme.colors
    val ap = LocalAppearance.current
    var themeSheet by remember { mutableStateOf(false) }
    val fontName = ap.fonts.firstOrNull { it.id == ap.fontId }?.name?.take(10) ?: "系统默认"
    val emojiName = ap.emojiFonts.firstOrNull { it.id == ap.emojiFontId }?.name?.take(10) ?: "系统默认"

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "外观", largeTitle = true, backText = "桌面", onBack = onBack) {
            SettingsGroup {
                SettingsRow(
                    title = "日夜模式",
                    value = when (mode) {
                        ThemeMode.FOLLOW_SYSTEM -> stringResource(R.string.theme_follow_system)
                        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                        ThemeMode.DARK -> stringResource(R.string.theme_dark)
                    },
                    glyph = SettingsGlyph.DAY_NIGHT,
                    tint = colors.accent,
                    divider = false,
                    onClick = { themeSheet = true },
                )
            }
            SettingsGap()
            SettingsGroup {
                SettingsRow(
                    title = "壁纸",
                    value = if (ap.wallpaper.isBlank()) "默认" else "已设置",
                    glyph = SettingsGlyph.PICTURE,
                    tint = colors.green,
                    onClick = onOpenWallpaper,
                )
                SettingsRow(
                    title = "图标",
                    value = if (ap.icons.isEmpty()) "默认" else "${ap.icons.size}个",
                    glyph = SettingsGlyph.VECTOR,
                    tint = colors.accent,
                    divider = false,
                    onClick = onOpenIcons,
                )
            }
            SettingsGap()
            SettingsGroup {
                SettingsRow(
                    title = "字体",
                    value = fontName,
                    glyph = SettingsGlyph.RERANK,
                    tint = colors.gray,
                    onClick = onOpenFonts,
                )
                SettingsRow(
                    title = "表情字体",
                    value = emojiName,
                    glyph = SettingsGlyph.VISION,
                    tint = colors.red,
                    divider = false,
                    onClick = onOpenEmojiFonts,
                )
            }
        }

        IosActionSheet(
            visible = themeSheet,
            actions = listOf(
                SheetAction(
                    title = stringResource(R.string.theme_follow_system),
                    selected = mode == ThemeMode.FOLLOW_SYSTEM,
                ) {
                    onModeChange(ThemeMode.FOLLOW_SYSTEM)
                    themeSheet = false
                },
                SheetAction(
                    title = stringResource(R.string.theme_light),
                    selected = mode == ThemeMode.LIGHT,
                ) {
                    onModeChange(ThemeMode.LIGHT)
                    themeSheet = false
                },
                SheetAction(
                    title = stringResource(R.string.theme_dark),
                    selected = mode == ThemeMode.DARK,
                ) {
                    onModeChange(ThemeMode.DARK)
                    themeSheet = false
                },
            ),
            cancelText = stringResource(R.string.cancel),
            onDismiss = { themeSheet = false },
        )
    }
}
