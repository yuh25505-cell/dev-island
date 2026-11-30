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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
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

// 一个圆形按钮的样子（锁屏和外观里的预览共用）。手电筒高度约占圆的 56%，相机宽度约占圆的 51%，和苹果手机的比例一致
@Composable
internal fun LockGlyphCircle(
    glyph: LockGlyph,
    circle: Color,
    ink: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val box = if (glyph == LockGlyph.TORCH) size * 0.56f else size * 0.51f
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(circle),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(box)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            if (glyph == LockGlyph.TORCH) drawTorch(ink) else drawCamera(ink)
        }
    }
}

// 以 24 格为标准画手电筒：
// 网头：横向扁宽圆角矩形，顶部略带弧度，高度很扁；顶上的平线短一些，底下宽度不变
// 分界线：网头和下面主体之间留一条横向细缝
// 连接肩部：从网头主体向下带弧度收窄，接到手柄
// 手柄：竖直长条圆角机身，边缘圆润，宽 5.8 格
// 按钮：手柄中上部一个竖向小圆角椅圆，里面的浅色高光圆点在下面
private fun DrawScope.drawTorch(color: Color) {
    val u = size.width / 24f
    val lens = Path().apply {
        addRoundRect(
            RoundRect(
                left = 7.2f * u,
                top = 0.5f * u,
                right = 16.8f * u,
                bottom = 2.6f * u,
                topLeftCornerRadius = CornerRadius(2.3f * u, 1.3f * u),
                topRightCornerRadius = CornerRadius(2.3f * u, 1.3f * u),
                bottomRightCornerRadius = CornerRadius(0.8f * u),
                bottomLeftCornerRadius = CornerRadius(0.8f * u),
            ),
        )
    }
    drawPath(lens, color)
    val body = Path().apply {
        moveTo(8.4f * u, 3.5f * u)
        lineTo(15.6f * u, 3.5f * u)
        quadraticBezierTo(16.4f * u, 3.5f * u, 16.4f * u, 4.3f * u)
        lineTo(16.4f * u, 4.8f * u)
        cubicTo(16.4f * u, 6.2f * u, 14.9f * u, 6.4f * u, 14.9f * u, 7.8f * u)
        lineTo(14.9f * u, 20.7f * u)
        quadraticBezierTo(14.9f * u, 23.5f * u, 12.1f * u, 23.5f * u)
        lineTo(11.9f * u, 23.5f * u)
        quadraticBezierTo(9.1f * u, 23.5f * u, 9.1f * u, 20.7f * u)
        lineTo(9.1f * u, 7.8f * u)
        cubicTo(9.1f * u, 6.4f * u, 7.6f * u, 6.2f * u, 7.6f * u, 4.8f * u)
        lineTo(7.6f * u, 4.3f * u)
        quadraticBezierTo(7.6f * u, 3.5f * u, 8.4f * u, 3.5f * u)
        close()
    }
    drawPath(body, color)
    drawRoundRect(
        color = Color.Black,
        topLeft = Offset(10.9f * u, 11.2f * u),
        size = Size(2.2f * u, 5.2f * u),
        cornerRadius = CornerRadius(1.1f * u),
        blendMode = BlendMode.Clear,
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(11.55f * u, 14f * u),
        size = Size(0.9f * u, 1.8f * u),
        cornerRadius = CornerRadius(0.45f * u),
    )
}

// 相机：圆角机身、顶上正中间一小块矮矮的凸起、镜头一圈细空隙加中间圆心、右上角一个小点
private fun DrawScope.drawCamera(color: Color) {
    val u = size.width / 24f
    drawRoundRect(
        color = color,
        topLeft = Offset(0f, 4.9f * u),
        size = Size(24f * u, 16f * u),
        cornerRadius = CornerRadius(3.2f * u),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(8.2f * u, 3.1f * u),
        size = Size(7.6f * u, 3.6f * u),
        cornerRadius = CornerRadius(1.4f * u),
    )
    drawCircle(color = Color.Black, radius = 4.3f * u, center = Offset(12f * u, 12.9f * u), blendMode = BlendMode.Clear)
    drawCircle(color = color, radius = 2.7f * u, center = Offset(12f * u, 12.9f * u))
    drawCircle(color = Color.Black, radius = 1f * u, center = Offset(19.6f * u, 8.65f * u), blendMode = BlendMode.Clear)
}
