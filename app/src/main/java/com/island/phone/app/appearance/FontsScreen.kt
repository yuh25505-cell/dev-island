package com.island.phone.app.appearance

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsSliderRow
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.files.AppearanceFiles
import com.island.phone.data.files.AppearanceFonts
import com.island.phone.data.settings.AppearanceStore
import com.island.phone.data.settings.FontEntry
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun FontsScreen(emoji: Boolean, onBack: () -> Unit) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { AppearanceStore(context) }
    val scope = rememberCoroutineScope()
    val ap = LocalAppearance.current
    val list = if (emoji) ap.emojiFonts else ap.fonts
    val selected = if (emoji) ap.emojiFontId else ap.fontId
    val usingDefault = list.none { it.id == selected }
    var target by remember { mutableStateOf<FontEntry?>(null) }
    var confirm by remember { mutableStateOf<FontEntry?>(null) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    var scale by remember { mutableFloatStateOf(ap.fontScale) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val entry = AppearanceFiles.importFont(context, uri)
                if (entry == null) {
                    toastText = "字体文件无法使用"
                    toastOn = true
                } else {
                    store.addFont(emoji, entry)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(
            title = if (emoji) "表情字体" else "字体",
            largeTitle = false,
            backText = "外观",
            onBack = onBack,
        ) {
            if (!emoji) {
                SettingsGroup {
                    SettingsSliderRow(
                        title = "字体大小",
                        valueText = "${(scale * 100).roundToInt()}%",
                        value = scale,
                        min = 0.8f,
                        max = 1.4f,
                        step = 0.05f,
                        onChange = { v ->
                            if (v != scale) {
                                scale = v
                                scope.launch { store.setFontScale(v) }
                            }
                        },
                    )
                }
                SettingsGap()
            }
            SettingsGroup {
                AppearanceRow(
                    title = "系统默认",
                    divider = list.isNotEmpty(),
                    checked = usingDefault,
                    onClick = {
                        if (!usingDefault) {
                            scope.launch { store.selectFont(emoji, "") }
                        }
                    },
                )
                list.forEachIndexed { index, font ->
                    val family = remember(font.path) { AppearanceFonts.previewFamily(font.path) }
                    AppearanceRow(
                        title = font.name,
                        titleFamily = family,
                        value = if (emoji) "😀🌸🐱" else "",
                        valueFamily = family,
                        divider = index < list.lastIndex,
                        checked = font.id == selected,
                        onClick = { target = font },
                    )
                }
            }
            SettingsGap()
            SettingsGroup {
                AppearanceCenterRow(
                    title = "添加字体",
                    color = colors.accent,
                    onClick = { picker.launch(arrayOf("*/*")) },
                )
            }
        }

        val t = target
        IosActionSheet(
            visible = t != null,
            actions = if (t == null) {
                emptyList()
            } else {
                buildList {
                    if (t.id != selected) {
                        add(
                            SheetAction(title = "使用此字体") {
                                target = null
                                scope.launch { store.selectFont(emoji, t.id) }
                            },
                        )
                    }
                    add(
                        SheetAction(title = "删除字体", destructive = true) {
                            target = null
                            confirm = t
                        },
                    )
                }
            },
            cancelText = "取消",
            onDismiss = { target = null },
        )

        val c = confirm
        IosActionSheet(
            visible = c != null,
            actions = if (c == null) {
                emptyList()
            } else {
                listOf(
                    SheetAction(title = "确认删除", destructive = true) {
                        confirm = null
                        scope.launch {
                            store.removeFont(emoji, c.id)
                            AppearanceFiles.deleteFont(c.path)
                        }
                    },
                )
            },
            cancelText = "取消",
            onDismiss = { confirm = null },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}
