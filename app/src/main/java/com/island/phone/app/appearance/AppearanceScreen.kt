package com.island.phone.app.appearance

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.island.phone.R
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGlyph
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.core.theme.IslandTheme
import com.island.phone.core.theme.ThemeMode
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosAlertDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun stamp(): String = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())

@Composable
fun AppearanceScreen(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenIcons: () -> Unit,
    onOpenFonts: () -> Unit,
    onOpenEmojiFonts: () -> Unit,
    onThemeImported: () -> Unit = {},
    onOpenLockWallpaper: () -> Unit = {},
) {
    val colors = IslandTheme.colors
    val ap = LocalAppearance.current
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var themeSheet by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pendingTheme by remember { mutableStateOf<Uri?>(null) }
    var alertOn by remember { mutableStateOf(false) }
    var alertText by remember { mutableStateOf("") }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    val fontName = ap.fonts.firstOrNull { it.id == ap.fontId }?.name?.take(10) ?: "系统默认"
    val emojiName = ap.emojiFonts.firstOrNull { it.id == ap.emojiFontId }?.name?.take(10) ?: "系统默认"

    val exportTheme = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val ok = DesktopThemeTransfer.export(context, uri)
                busy = false
                toastText = if (ok) "已导出" else "导出失败"
                toastOn = true
            }
        }
    }
    val pickTheme = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingTheme = uri
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "外观", largeTitle = true, onTitleClick = onBack) {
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
                    title = "锁屏壁纸",
                    value = if (ap.lockWallpaper.isBlank()) "默认" else "已设置",
                    glyph = SettingsGlyph.PICTURE,
                    tint = colors.accent,
                    onClick = onOpenLockWallpaper,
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
            SettingsGap()
            SettingsGroup {
                SettingsActionRow(title = "导出桌面主题", enabled = !busy, divider = true) {
                    exportTheme.launch("island-desktop-${stamp()}.zip")
                }
                SettingsActionRow(title = "导入桌面主题", enabled = !busy) {
                    pickTheme.launch(arrayOf("*/*"))
                }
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

        val themeUri = pendingTheme
        IosActionSheet(
            visible = themeUri != null,
            actions = if (themeUri == null) {
                emptyList()
            } else {
                listOf(
                    SheetAction(title = "导入并替换当前桌面", destructive = true) {
                        pendingTheme = null
                        scope.launch {
                            busy = true
                            val error = DesktopThemeTransfer.import(context, themeUri)
                            busy = false
                            if (error == null) {
                                onThemeImported()
                                toastText = "已导入"
                                toastOn = true
                            } else {
                                alertText = error
                                alertOn = true
                            }
                        }
                    },
                )
            },
            cancelText = "取消",
            onDismiss = { pendingTheme = null },
        )

        IosAlertDialog(
            visible = alertOn,
            title = "导入失败",
            message = alertText,
            okText = "好",
            onDismiss = { alertOn = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}
