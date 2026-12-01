package com.island.phone.ui.dialog

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.island.phone.core.theme.IslandTheme
import kotlinx.coroutines.launch

// 底部卡片页的控制器。内容里需要把卡片拉到全高时（比如点进输入框），调用 expand()
class IosSheetState {
    private val request = mutableIntStateOf(0)
    val expandRequest: Int get() = request.intValue
    fun expand() {
        request.intValue += 1
    }
}

@Composable
fun rememberIosSheetState(): IosSheetState = remember { IosSheetState() }

// 苹果样式的底部卡片页：顶部圆角 12、顶部小把手，可以拖到中等高度或全高，往下拉关闭
// header 放在把手下面，也是可以拖动的区域；content 在下面，可以上下滑动
@Composable
fun IosSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    state: IosSheetState = rememberIosSheetState(),
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = IslandTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    BackHandler(enabled = visible, onBack = onDismiss)

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(200)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusTop = WindowInsets.statusBars.getTop(density)
            val gap = with(density) { 10.dp.toPx() }
            val fullPx = (constraints.maxHeight - statusTop - gap).coerceAtLeast(300f)
            val mediumPx = fullPx * 0.6f
            val height = remember { Animatable(mediumPx) }

            LaunchedEffect(visible) {
                if (visible) height.snapTo(mediumPx)
            }
            LaunchedEffect(state.expandRequest) {
                if (state.expandRequest > 0 && visible) {
                    height.animateTo(fullPx, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
                }
            }

            BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
                val cap = (constraints.maxHeight - statusTop - gap).coerceAtLeast(200f)
                AnimatedVisibility(
                    visible = visible,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                        initialOffsetY = { it },
                    ),
                    exit = slideOutVertically(
                        animationSpec = tween(250),
                        targetOffsetY = { it },
                    ),
                ) {
                    val shownPx = minOf(height.value, cap)
                    val dragState = rememberDraggableState { delta ->
                        scope.launch { height.snapTo((height.value - delta).coerceIn(0f, fullPx)) }
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(with(density) { shownPx.toDp() })
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            .background(colors.groupedBackground)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .draggable(
                                    orientation = Orientation.Vertical,
                                    state = dragState,
                                    onDragStopped = { velocity ->
                                        val now = minOf(height.value, cap)
                                        when {
                                            velocity > 1500f -> {
                                                if (now > mediumPx * 1.15f) {
                                                    height.animateTo(mediumPx, spring(stiffness = Spring.StiffnessMediumLow))
                                                } else {
                                                    onDismiss()
                                                }
                                            }
                                            velocity < -1500f ->
                                                height.animateTo(fullPx, spring(stiffness = Spring.StiffnessMediumLow))
                                            now < mediumPx * 0.7f -> onDismiss()
                                            now > (mediumPx + fullPx) / 2f ->
                                                height.animateTo(fullPx, spring(stiffness = Spring.StiffnessMediumLow))
                                            else ->
                                                height.animateTo(mediumPx, spring(stiffness = Spring.StiffnessMediumLow))
                                        }
                                    },
                                ),
                        ) {
                            Box(
                                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .width(36.dp)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(colors.gray3),
                                )
                            }
                            header()
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            content()
                            Spacer(Modifier.navigationBarsPadding().height(24.dp))
                        }
                    }
                }
            }
        }
    }
}
