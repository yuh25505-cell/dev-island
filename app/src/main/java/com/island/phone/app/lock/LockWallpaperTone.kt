package com.island.phone.app.lock

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.island.phone.data.files.ImageSourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 锁屏壁纸上两块地方的明暗：顶部（时间日期所在）和底部（手电筒、相机所在），数字越大越亮，0 到 1
internal class WallpaperLuma(val top: Float, val bottom: Float)

@Composable
internal fun rememberWallpaperLuma(source: String): WallpaperLuma? {
    val context = LocalContext.current.applicationContext
    val config = LocalConfiguration.current
    val aspect = config.screenWidthDp.toFloat() / config.screenHeightDp.toFloat().coerceAtLeast(1f)
    val state = produceState<WallpaperLuma?>(initialValue = null, source, aspect) {
        value = null
        if (source.isBlank()) return@produceState
        value = withContext(Dispatchers.Default) {
            val bitmap = ImageSourceLoader.peek(source) ?: ImageSourceLoader.load(context, source)
            if (bitmap == null) null else measure(bitmap, aspect)
        }
    }
    return state.value
}

// 壁纸铺满屏幕时会裁掉一部分，这里按裁完后真正看得见的那部分来量
private fun measure(bitmap: Bitmap, aspect: Float): WallpaperLuma {
    val bw = bitmap.width.toFloat()
    val bh = bitmap.height.toFloat()
    var vx = 0f
    var vy = 0f
    var vw = bw
    var vh = bh
    if (bw / bh > aspect) {
        vw = bh * aspect
        vx = (bw - vw) / 2f
    } else {
        vh = bw / aspect
        vy = (bh - vh) / 2f
    }
    val top = region(bitmap, vx, vy + vh * 0.05f, vw, vh * 0.30f)
    val bottom = region(bitmap, vx, vy + vh * 0.88f, vw, vh * 0.10f)
    return WallpaperLuma(top, bottom)
}

private fun region(bitmap: Bitmap, x: Float, y: Float, w: Float, h: Float): Float {
    val steps = 16
    var sum = 0f
    var count = 0
    for (i in 0 until steps) {
        for (j in 0 until steps) {
            val px = (x + w * (i + 0.5f) / steps).toInt().coerceIn(0, bitmap.width - 1)
            val py = (y + h * (j + 0.5f) / steps).toInt().coerceIn(0, bitmap.height - 1)
            val c = bitmap.getPixel(px, py)
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            sum += (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            count++
        }
    }
    return if (count == 0) 0.5f else sum / count
}
