package com.island.phone.app.appearance

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.app.lock.LockGlyph
import com.island.phone.app.lock.LockGlyphCircle
import com.island.phone.app.lock.LockTone
import com.island.phone.app.lock.rememberLockLook
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.files.HomeWidgetImages
import com.island.phone.data.settings.AppearanceStore
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosColorDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import com.island.phone.ui.image.SourceImage
import kotlinx.coroutines.launch

@Composable
fun LockWallpaperScreen(onBack: () -> Unit) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { AppearanceStore(context) }
    val scope = rememberCoroutineScope()
    val ap = LocalAppearance.current
    val wallpaper = ap.lockWallpaper
    val look = rememberLockLook(wallpaper)
    var resetSheet by remember { mutableStateOf(false) }
    var toneKey by remember { mutableStateOf<String?>(null) }
    var colorKey by remember { mutableStateOf<String?>(null) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = HomeWidgetImages.importPicked(context, uri)
                if (path == null) {
                    toastText = "图片读取失败"
                    toastOn = true
                } else {
                    val saved = HomeWidgetImages.commit(context, listOf(path), listOf(wallpaper))
                    val newPath = saved.firstOrNull().orEmpty()
                    store.setLockWallpaper(newPath)
                    if (newPath.isBlank()) {
                        toastText = "图片保存失败"
                        toastOn = true
                    }
                }
            }
        }
    }
    val pick: () -> Unit = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val backdrop = Brush.verticalGradient(
        listOf(lerp(colors.background, colors.accent, 0.22f), colors.background),
    )

    fun hasCustom(key: String): Boolean =
        ap.lockColors.containsKey(LockTone.colorKey(key, false)) || ap.lockColors.containsKey(LockTone.colorKey(key, true))

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "锁屏壁纸", largeTitle = false, backText = "外观", onBack = onBack) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                val shape = RoundedCornerShape(28.dp)
                Box(
                    Modifier
                        .width(180.dp)
                        .aspectRatio(9f / 19.5f)
                        .clip(shape)
                        .background(backdrop)
                        .border(1.dp, colors.separator, shape),
                ) {
                    if (wallpaper.isNotBlank()) {
                        SourceImage(wallpaper, Modifier.fillMaxSize())
                        if (colors.isDark) {
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
                        }
                    }
                    Column(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BasicText(
                            text = "7月13日 周日",
                            style = TextStyle(color = look.date, fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        )
                        BasicText(
                            text = "14:20",
                            style = TextStyle(
                                color = look.time,
                                fontSize = 46.sp,
                                lineHeight = 52.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                    Row(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LockGlyphCircle(LockGlyph.TORCH, look.torchCircle, look.torchGlyph, 32.dp)
                        LockGlyphCircle(LockGlyph.CAMERA, look.cameraCircle, look.cameraGlyph, 32.dp)
                    }
                }
            }
            SettingsGroup {
                AppearanceRow(title = "选择壁纸", divider = false, onClick = pick)
            }
            if (wallpaper.isNotBlank()) {
                SettingsGap()
                SettingsGroup {
                    AppearanceCenterRow(title = "恢复默认锁屏壁纸", color = colors.red, onClick = { resetSheet = true })
                }
            }
            SettingsGap()
            SettingsGroup {
                LockTone.keys.forEachIndexed { index, key ->
                    AppearanceRow(
                        title = LockTone.title(key),
                        value = if (hasCustom(key)) "自定义" else LockTone.valueName(ap.lockTones[key] ?: LockTone.AUTO),
                        divider = index < LockTone.keys.lastIndex,
                        onClick = { toneKey = key },
                    )
                }
            }
        }

        val pickedKey = toneKey
        val currentTone = if (pickedKey == null) LockTone.AUTO else ap.lockTones[pickedKey] ?: LockTone.AUTO
        val pickedCustom = pickedKey != null && hasCustom(pickedKey)
        IosActionSheet(
            visible = pickedKey != null,
            actions = if (pickedKey == null) {
                emptyList()
            } else {
                listOf(
                    SheetAction(title = "自定义颜色", selected = pickedCustom) {
                        toneKey = null
                        colorKey = pickedKey
                    },
                ) + listOf(LockTone.AUTO, LockTone.LIGHT, LockTone.DARK).map { tone ->
                    SheetAction(title = LockTone.valueName(tone), selected = !pickedCustom && currentTone == tone) {
                        toneKey = null
                        scope.launch {
                            store.setLockTone(pickedKey, tone)
                            store.setLockColors(pickedKey, null, null)
                        }
                    }
                }
            },
            cancelText = "取消",
            onDismiss = { toneKey = null },
        )

        val colorPicked = colorKey
        IosColorDialog(
            visible = colorPicked != null,
            title = LockTone.title(colorPicked ?: LockTone.TIME),
            lightColor = colorPicked?.let { ap.lockColors[LockTone.colorKey(it, false)] },
            darkColor = colorPicked?.let { ap.lockColors[LockTone.colorKey(it, true)] },
            startDark = colors.isDark,
            onSave = { light, dark ->
                colorKey = null
                if (colorPicked != null) {
                    scope.launch { store.setLockColors(colorPicked, light, dark) }
                }
            },
            onDismiss = { colorKey = null },
        )

        IosActionSheet(
            visible = resetSheet,
            actions = listOf(
                SheetAction(title = "恢复默认锁屏壁纸", destructive = true) {
                    resetSheet = false
                    scope.launch {
                        HomeWidgetImages.commit(context, emptyList(), listOf(wallpaper))
                        store.setLockWallpaper("")
                    }
                },
            ),
            cancelText = "取消",
            onDismiss = { resetSheet = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}
