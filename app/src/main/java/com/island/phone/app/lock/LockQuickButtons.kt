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
import androidx.compose.ui.unit.dp

// 锁屏底部的手电筒（左）和相机（右）。lightContent 为真表示背后偏暗，按钮用浅色底；为假表示背后偏亮，按钮用深色底
@Composable
internal fun LockQuickButtons(lightContent: Boolean, modifier: Modifier = Modifier) {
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
            QuickButton(lightContent = lightContent, lit = torchOn, onClick = {
                try {
                    val m = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                    m.setTorchMode(torchId, !torchOn)
                } catch (e: Exception) {
                }
            }) { color -> drawTorch(color) }
        } else {
            Spacer(Modifier.size(50.dp))
        }
        QuickButton(lightContent = lightContent, lit = false, onClick = {
            try {
                context.startActivity(
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: Exception) {
            }
        }) { color -> drawCamera(color) }
    }
}

@Composable
private fun QuickButton(
    lightContent: Boolean,
    lit: Boolean,
    onClick: () -> Unit,
    icon: DrawScope.(Color) -> Unit,
) {
    val circle = when {
        lit -> Color.White.copy(alpha = 0.95f)
        lightContent -> Color.White.copy(alpha = 0.25f)
        else -> Color.Black.copy(alpha = 0.22f)
    }
    val glyph = if (lit) Color(0xFF1C1C1E) else Color.White.copy(alpha = 0.95f)
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(circle)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(22.dp)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            icon(glyph)
        }
    }
}

private fun DrawScope.drawTorch(color: Color) {
    val w = size.width
    val h = size.height
    drawRoundRect(color = color, topLeft = Offset(w * 0.22f, 0f), size = Size(w * 0.56f, h * 0.3f), cornerRadius = CornerRadius(w * 0.1f))
    drawRoundRect(color = color, topLeft = Offset(w * 0.32f, h * 0.26f), size = Size(w * 0.36f, h * 0.74f), cornerRadius = CornerRadius(w * 0.12f))
    drawRoundRect(
        color = Color.Black,
        topLeft = Offset(w * 0.45f, h * 0.46f),
        size = Size(w * 0.1f, h * 0.2f),
        cornerRadius = CornerRadius(w * 0.05f),
        blendMode = BlendMode.Clear,
    )
}

private fun DrawScope.drawCamera(color: Color) {
    val w = size.width
    val h = size.height
    drawRoundRect(color = color, topLeft = Offset(0f, h * 0.2f), size = Size(w, h * 0.72f), cornerRadius = CornerRadius(w * 0.16f))
    drawRoundRect(color = color, topLeft = Offset(w * 0.3f, h * 0.08f), size = Size(w * 0.4f, h * 0.2f), cornerRadius = CornerRadius(w * 0.06f))
    drawCircle(color = Color.Black, radius = w * 0.25f, center = Offset(w / 2f, h * 0.56f), blendMode = BlendMode.Clear)
    drawCircle(color = color, radius = w * 0.14f, center = Offset(w / 2f, h * 0.56f))
}
