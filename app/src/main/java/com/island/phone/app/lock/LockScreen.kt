package com.island.phone.app.lock

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.island.phone.app.appearance.LocalAppearance
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.notice.LockNoticeStore
import com.island.phone.ui.image.SourceImage

@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val colors = IslandTheme.colors
    val finish by rememberUpdatedState(onUnlocked)
    val notices by LockNoticeStore.notices.collectAsStateWithLifecycle()
    val lockWallpaper = LocalAppearance.current.lockWallpaper
    val luma = if (lockWallpaper.isNotBlank()) rememberWallpaperLuma(lockWallpaper) else null
    // 夜间壁纸上会盖一层淡黑，实际看到的比原图暗一点
    val shade = if (colors.isDark) 0.7f else 1f
    // 真：那一块背后偏暗，字和按钮用浅色；假：偏亮，用深色；空：没设壁纸，跟主题走
    val topDark: Boolean? = luma?.let { it.top * shade < 0.6f }
    val bottomDark: Boolean = luma?.let { it.bottom * shade < 0.6f } ?: colors.isDark
    val timeColor = when (topDark) {
        null -> Color.Unspecified
        true -> Color.White
        false -> Color(0xFF1C1C1E)
    }
    val dateColor = when (topDark) {
        null -> Color.Unspecified
        true -> Color.White.copy(alpha = 0.75f)
        false -> Color(0xFF1C1C1E).copy(alpha = 0.65f)
    }
    var heightPx by remember { mutableFloatStateOf(1f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var unlocking by remember { mutableStateOf(false) }

    val dragState = rememberDraggableState { delta ->
        if (!unlocking) offsetY = (offsetY + delta).coerceAtMost(0f)
    }
    val backdrop = Brush.verticalGradient(
        listOf(lerp(colors.background, colors.accent, 0.22f), colors.background),
    )

    Box(
        Modifier
            .fillMaxSize()
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (!unlocking) {
                        val open = offsetY < -heightPx * 0.25f || velocity < -1200f
                        if (open) {
                            unlocking = true
                            animate(
                                initialValue = offsetY,
                                targetValue = -heightPx,
                                initialVelocity = velocity,
                                animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f),
                            ) { value, _ -> offsetY = value.coerceAtMost(0f) }
                            finish()
                        } else {
                            animate(
                                initialValue = offsetY,
                                targetValue = 0f,
                                initialVelocity = velocity,
                                animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f),
                            ) { value, _ -> offsetY = value.coerceAtMost(0f) }
                        }
                    }
                },
            )
            .onSizeChanged { heightPx = it.height.toFloat() }
            .graphicsLayer { translationY = offsetY }
            .background(backdrop),
    ) {
        // 锁屏壁纸只铺在锁屏这一页后面，没设置时还是原来的渐变底色
        if (lockWallpaper.isNotBlank()) {
            SourceImage(lockWallpaper, Modifier.fillMaxSize())
            if (colors.isDark) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
            }
        }
        LockClock(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp),
            timeColor = timeColor,
            dateColor = dateColor,
        )
        LockNoticeList(
            notices = notices,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 112.dp),
        )
        LockQuickButtons(
            lightContent = bottomDark,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 40.dp, end = 40.dp, bottom = 40.dp),
        )
    }
}
