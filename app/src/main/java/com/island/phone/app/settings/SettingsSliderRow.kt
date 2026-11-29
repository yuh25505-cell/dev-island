package com.island.phone.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.core.theme.IslandTheme
import kotlin.math.roundToInt

@Composable
fun SettingsSliderRow(
    title: String,
    valueText: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    onChange: (Float) -> Unit,
) {
    val colors = IslandTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                modifier = Modifier.weight(1f),
                style = TextStyle(color = colors.label, fontSize = 17.sp),
            )
            BasicText(
                text = valueText,
                style = TextStyle(color = colors.secondaryLabel, fontSize = 17.sp),
            )
        }
        Spacer(Modifier.height(6.dp))
        IosSlider(value = value, min = min, max = max, step = step, onChange = onChange)
    }
}

@Composable
fun IosSlider(value: Float, min: Float, max: Float, step: Float, onChange: (Float) -> Unit) {
    val colors = IslandTheme.colors
    val density = LocalDensity.current
    val thumb = with(density) { 28.dp.toPx() }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val currentOnChange by rememberUpdatedState(onChange)
    val fraction = ((value - min) / (max - min)).coerceIn(0f, 1f)
    val track = if (colors.isDark) colors.gray4 else colors.gray5

    val update: (Float) -> Unit = { x ->
        val f = ((x - thumb / 2f) / (widthPx - thumb).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val raw = min + f * (max - min)
        currentOnChange((Math.round(raw / step) * step).coerceIn(min, max))
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(Unit) { detectTapGestures { offset -> update(offset.x) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragStart = { offset -> update(offset.x) }) { change, _ ->
                    change.consume()
                    update(change.position.x)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(track),
        )
        Box(
            Modifier
                .width(with(density) { (fraction * (widthPx - thumb) + thumb / 2f).toDp() })
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.accent),
        )
        Box(
            Modifier
                .offset { IntOffset((fraction * (widthPx - thumb)).roundToInt(), 0) }
                .size(28.dp)
                .shadow(3.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}
