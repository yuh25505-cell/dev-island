package com.island.phone.app.lock

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class LockGlyph { TORCH, CAMERA }

private val LitInk = Color(0xFF1C1C1E)

// 锁屏底部的手电筒（左）和相机（右）。颜色都从 look 里拿
@Composable
internal fun LockQuickButtons(look: LockLook, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val torchId = remember {
        try {
            val m = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            m.cameraIdList.firstOrNull {
                m.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (e: Exception) {
            null
        }
    }
    var torchOn by remember { mutableStateOf(false) }

    DisposableEffect(torchId) {
        val manager = try {
            context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        } catch (e: Exception) {
            null
        }
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == torchId) torchOn = enabled
            }
        }
        try {
            manager?.registerTorchCallback(callback, null)
        } catch (e: Exception) {
        }
        onDispose {
            try {
                manager?.unregisterTorchCallback(callback)
            } catch (e: Exception) {
            }
        }
    }

    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (torchId != null) {
            val source = remember { MutableInteractionSource() }
            LockGlyphCircle(
                glyph = LockGlyph.TORCH,
                circle = if (torchOn) Color.White.copy(alpha = 0.95f) else look.torchCircle,
                ink = if (torchOn) LitInk else look.torchGlyph,
                size = 50.dp,
                modifier = Modifier.clickable(interactionSource = source, indication = null) {
                    try {
                        val m = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                        m.setTorchMode(torchId, !torchOn)
                    } catch (e: Exception) {
                    }
                },
            )
        } else {
            Spacer(Modifier.size(50.dp))
        }
        val cameraSource = remember { MutableInteractionSource() }
        LockGlyphCircle(
            glyph = LockGlyph.CAMERA,
            circle = look.cameraCircle,
            ink = look.cameraGlyph,
            size = 50.dp,
            modifier = Modifier.clickable(interactionSource = cameraSource, indication = null) {
                try {
                    context.startActivity(
                        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } catch (e: Exception) {
                }
            },
        )
    }
}

// 一个圆形按钮的样子（锁屏和外观里的预览共用），图标占圆的一半左右
@Composable
internal fun LockGlyphCircle(
    glyph: LockGlyph,
    circle: Color,
    ink: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(circle),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(size * 0.5f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            if (glyph == LockGlyph.TORCH) drawTorch(ink) else drawCamera(ink)
        }
    }
}

// 以 24 格为标准画：宽的圆角头、稍窄的机身、机身上挂一个开关槽
private fun DrawScope.drawTorch(color: Color) {
    val u = size.width / 24f
    drawRoundRect(
        color = color,
        topLeft = Offset(5.2f * u, 0.5f * u),
        size = Size(13.6f * u, 6.4f * u),
        cornerRadius = CornerRadius(2.2f * u),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(7.4f * u, 5.4f * u),
        size = Size(9.2f * u, 18f * u),
        cornerRadius = CornerRadius(2.8f * u),
    )
    drawRoundRect(
        color = Color.Black,
        topLeft = Offset(10.6f * u, 9.8f * u),
        size = Size(2.8f * u, 6f * u),
        cornerRadius = CornerRadius(1.4f * u),
        blendMode = BlendMode.Clear,
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(11.4f * u, 10.8f * u),
        size = Size(1.2f * u, 2.4f * u),
        cornerRadius = CornerRadius(0.6f * u),
    )
}

// 相机：圆角机身、顶上一块凸起、镜头一圈空隙加中间圆心、右上角一个小点
private fun DrawScope.drawCamera(color: Color) {
    val u = size.width / 24f
    drawRoundRect(
        color = color,
        topLeft = Offset(0f, 4.6f * u),
        size = Size(24f * u, 17.4f * u),
        cornerRadius = CornerRadius(4.2f * u),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(6.6f * u, 1.8f * u),
        size = Size(7.6f * u, 4.4f * u),
        cornerRadius = CornerRadius(1.6f * u),
    )
    drawCircle(color = Color.Black, radius = 5.6f * u, center = Offset(12f * u, 13.4f * u), blendMode = BlendMode.Clear)
    drawCircle(color = color, radius = 3.3f * u, center = Offset(12f * u, 13.4f * u))
    drawCircle(color = Color.Black, radius = 1.15f * u, center = Offset(19.4f * u, 8.6f * u), blendMode = BlendMode.Clear)
}
