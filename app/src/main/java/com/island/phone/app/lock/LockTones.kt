package com.island.phone.app.lock

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.island.phone.app.appearance.LocalAppearance
import com.island.phone.core.theme.IslandTheme

// 锁屏可以单独调深浅的 6 个地方，以及每个地方的三种选择；每个地方还能在浅色时、深色时各自自定义颜色
internal object LockTone {
    const val TIME = "time"
    const val DATE = "date"
    const val TORCH_ICON = "torch_icon"
    const val CAMERA_ICON = "camera_icon"
    const val CAMERA_BG = "camera_bg"
    const val TORCH_BG = "torch_bg"

    const val AUTO = 0
    const val LIGHT = 1
    const val DARK = 2

    val keys = listOf(TIME, DATE, TORCH_ICON, CAMERA_ICON, CAMERA_BG, TORCH_BG)

    fun title(key: String): String = when (key) {
        TIME -> "时间"
        DATE -> "日期"
        TORCH_ICON -> "手电筒"
        CAMERA_ICON -> "相机"
        CAMERA_BG -> "相机背景"
        else -> "手电筒背景"
    }

    fun valueName(tone: Int): String = when (tone) {
        LIGHT -> "浅色"
        DARK -> "深色"
        else -> "跟随壁纸"
    }

    // 自定义颜色存的名字：浅色时用 _light，深色时用 _dark
    fun colorKey(key: String, dark: Boolean): String = key + if (dark) "_dark" else "_light"
}

private val Ink = Color(0xFF1C1C1E)

// 锁屏上这 6 个地方最后用的颜色：自己定了颜色就用自己的，没定就看选的深浅，再没选就看壁纸明暗和日夜间
internal class LockLook(
    val time: Color,
    val date: Color,
    val torchGlyph: Color,
    val cameraGlyph: Color,
    val torchCircle: Color,
    val cameraCircle: Color,
)

@Composable
internal fun rememberLockLook(wallpaper: String): LockLook {
    val colors = IslandTheme.colors
    val appearance = LocalAppearance.current
    val tones = appearance.lockTones
    val customs = appearance.lockColors
    val luma = if (wallpaper.isNotBlank()) rememberWallpaperLuma(wallpaper) else null
    // 夜间壁纸上会盖一层淡黑，实际看到的比原图暗一点
    val shade = if (colors.isDark) 0.7f else 1f
    val topDark: Boolean? = luma?.let { it.top * shade < 0.6f }
    val bottomDark: Boolean = luma?.let { it.bottom * shade < 0.6f } ?: colors.isDark

    fun tone(key: String): Int = tones[key] ?: LockTone.AUTO
    // 当前是日间还是夜间，就取哪一套自定义颜色
    fun custom(key: String): Color? = customs[LockTone.colorKey(key, colors.isDark)]?.let { Color(it) }

    val textLight: Boolean? = when (tone(LockTone.TIME)) {
        LockTone.LIGHT -> true
        LockTone.DARK -> false
        else -> topDark
    }
    val dateLight: Boolean? = when (tone(LockTone.DATE)) {
        LockTone.LIGHT -> true
        LockTone.DARK -> false
        else -> topDark
    }
    fun glyph(key: String): Color =
        custom(key) ?: if (tone(key) == LockTone.DARK) Ink.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.95f)
    fun circle(key: String): Color = custom(key) ?: when (tone(key)) {
        LockTone.LIGHT -> Color.White.copy(alpha = 0.4f)
        LockTone.DARK -> Color.Black.copy(alpha = 0.3f)
        else -> if (bottomDark) Color.White.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.22f)
    }

    return LockLook(
        time = custom(LockTone.TIME) ?: when (textLight) {
            null -> colors.label
            true -> Color.White
            false -> Ink
        },
        date = custom(LockTone.DATE) ?: when (dateLight) {
            null -> colors.secondaryLabel
            true -> Color.White.copy(alpha = 0.75f)
            false -> Ink.copy(alpha = 0.65f)
        },
        torchGlyph = glyph(LockTone.TORCH_ICON),
        cameraGlyph = glyph(LockTone.CAMERA_ICON),
        torchCircle = circle(LockTone.TORCH_BG),
        cameraCircle = circle(LockTone.CAMERA_BG),
    )
}
