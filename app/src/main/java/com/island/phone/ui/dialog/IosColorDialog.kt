package com.island.phone.ui.dialog

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.core.theme.IslandTheme
import kotlin.math.roundToInt

private fun argb(value: Long): Int = value.toInt()

private val Swatches = listOf(
    argb(0xFFFFFFFF), argb(0xFFF2F2F7), argb(0xFFC7C7CC), argb(0xFF8E8E93),
    argb(0xFF3A3A3C), argb(0xFF1C1C1E), argb(0xFF000000), argb(0xFFFF3B30),
    argb(0xFFFF9500), argb(0xFFFFCC00), argb(0xFF34C759), argb(0xFF30B0C7),
    argb(0xFF007AFF), argb(0xFF5856D6), argb(0xFFAF52DE), argb(0xFFFF2D55),
)

private fun hexOf(value: Int?): String =
    if (value == null) "" else String.format("%06X", value and 0xFFFFFF)

// 选颜色的专属弹窗：分浅色时、深色时两套颜色，可以一键把一套同步给另一套
// lightColor、darkColor 为空表示还没自定义（用默认颜色）
@Composable
fun IosColorDialog(
    visible: Boolean,
    title: String,
    lightColor: Int?,
    darkColor: Int?,
    startDark: Boolean,
    onSave: (Int?, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = IslandTheme.colors
    val focus = LocalFocusManager.current
    var light by remember { mutableStateOf(lightColor) }
    var dark by remember { mutableStateOf(darkColor) }
    var onDark by remember { mutableStateOf(startDark) }
    var hex by remember { mutableStateOf(hexOf(if (startDark) darkColor else lightColor)) }

    val current: Int? = if (onDark) dark else light
    val setCurrent: (Int?) -> Unit = { v -> if (onDark) dark = v else light = v }
    val dismiss: () -> Unit = {
        focus.clearFocus()
        onDismiss()
    }

    LaunchedEffect(visible) {
        if (visible) {
            light = lightColor
            dark = darkColor
            onDark = startDark
            hex = hexOf(if (startDark) darkColor else lightColor)
        }
    }
    BackHandler(enabled = visible, onBack = dismiss)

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
                        onClick = dismiss,
                    ),
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 1.1f),
                exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.96f),
            ) {
                Column(
                    Modifier
                        .width(300.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.secondaryBackground)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .verticalScroll(rememberScrollState()),
                ) {
                    Box(
                        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = title,
                            style = TextStyle(
                                color = colors.label,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }

                    ColorTabs(onDark = onDark) { dark2 ->
                        focus.clearFocus()
                        onDark = dark2
                        hex = hexOf(if (dark2) dark else light)
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.gray4)
                                .border(0.5.dp, colors.separator, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (current != null) {
                                Box(Modifier.fillMaxSize().background(Color(current)))
                            } else {
                                BasicText(
                                    text = "默认",
                                    style = TextStyle(color = colors.label, fontSize = 12.sp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Row(
                            Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.tertiaryBackground)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                text = "#",
                                style = TextStyle(color = colors.secondaryLabel, fontSize = 17.sp),
                            )
                            Spacer(Modifier.width(4.dp))
                            BasicTextField(
                                value = hex,
                                onValueChange = { input ->
                                    val clean = input.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6)
                                    hex = clean
                                    if (clean.length == 6) {
                                        val alpha = ((current ?: -1) ushr 24) and 0xFF
                                        val rgb = clean.toInt(16)
                                        setCurrent((alpha shl 24) or rgb)
                                    }
                                },
                                singleLine = true,
                                textStyle = TextStyle(color = colors.label, fontSize = 17.sp),
                                cursorBrush = SolidColor(colors.accent),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Column(
                        Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Swatches.chunked(8).forEach { rowColors ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                rowColors.forEach { swatch ->
                                    val picked = current != null && (current and 0xFFFFFF) == (swatch and 0xFFFFFF)
                                    Box(
                                        Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(swatch))
                                            .border(
                                                if (picked) 2.dp else 0.5.dp,
                                                if (picked) colors.accent else colors.separator,
                                                CircleShape,
                                            )
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                focus.clearFocus()
                                                val alpha = ((current ?: -1) ushr 24) and 0xFF
                                                setCurrent((alpha shl 24) or (swatch and 0xFFFFFF))
                                                hex = hexOf(swatch)
                                            },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = "透明度",
                            modifier = Modifier.width(56.dp),
                            style = TextStyle(color = colors.secondaryLabel, fontSize = 15.sp),
                            maxLines = 1,
                        )
                        val alphaValue = if (current == null) 1f else (((current ushr 24) and 0xFF) / 255f)
                        AlphaSlider(
                            value = alphaValue,
                            enabled = current != null,
                            modifier = Modifier.weight(1f),
                        ) { v ->
                            val base = current
                            if (base != null) {
                                val a = (v * 255f).roundToInt().coerceIn(0, 255)
                                setCurrent((a shl 24) or (base and 0xFFFFFF))
                            }
                        }
                        BasicText(
                            text = "${(alphaValue * 100f).roundToInt()}%",
                            modifier = Modifier.width(44.dp),
                            style = TextStyle(
                                color = colors.secondaryLabel,
                                fontSize = 15.sp,
                                textAlign = TextAlign.End,
                            ),
                            maxLines = 1,
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    ColorDivider()
                    Row(Modifier.fillMaxWidth().height(44.dp)) {
                        ColorButton(
                            text = "深浅同步",
                            color = colors.accent,
                            bold = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            focus.clearFocus()
                            val v = current
                            if (onDark) light = v else dark = v
                        }
                        Box(Modifier.width(0.5.dp).fillMaxHeight().background(colors.separator))
                        ColorButton(
                            text = "恢复默认",
                            color = colors.red,
                            bold = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            focus.clearFocus()
                            light = null
                            dark = null
                            hex = ""
                        }
                    }
                    ColorDivider()
                    Row(Modifier.fillMaxWidth().height(44.dp)) {
                        ColorButton(
                            text = "取消",
                            color = colors.accent,
                            bold = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = dismiss,
                        )
                        Box(Modifier.width(0.5.dp).fillMaxHeight().background(colors.separator))
                        ColorButton(
                            text = "完成",
                            color = colors.accent,
                            bold = true,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            focus.clearFocus()
                            onSave(light, dark)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorTabs(onDark: Boolean, onPick: (Boolean) -> Unit) {
    val colors = IslandTheme.colors
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.fill)
            .padding(2.dp),
    ) {
        listOf(false to "浅色时", true to "深色时").forEach { (isDarkTab, name) ->
            val on = onDark == isDarkTab
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (on) colors.tertiaryBackground else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onPick(isDarkTab) },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = name,
                    style = TextStyle(
                        color = colors.label,
                        fontSize = 13.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                )
            }
        }
    }
}

@Composable
private fun AlphaSlider(
    value: Float,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
) {
    val colors = IslandTheme.colors
    val radius = with(LocalDensity.current) { 12.dp.toPx() }
    val trackHeight = with(LocalDensity.current) { 4.dp.toPx() }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val latest by rememberUpdatedState(onChange)
    val toValue: (Float) -> Float = { x ->
        val span = (widthPx - radius * 2f).coerceAtLeast(1f)
        ((x - radius) / span).coerceIn(0f, 1f)
    }

    Canvas(
        modifier
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(enabled) {
                if (enabled) detectTapGestures { offset -> latest(toValue(offset.x)) }
            }
            .pointerInput(enabled) {
                if (enabled) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        latest(toValue(change.position.x))
                    }
                }
            },
    ) {
        val centerY = size.height / 2f
        val span = (size.width - radius * 2f).coerceAtLeast(1f)
        val thumbX = radius + span * value
        drawRoundRect(
            color = colors.gray4,
            topLeft = Offset(radius, centerY - trackHeight / 2f),
            size = Size(span, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        if (enabled) {
            drawRoundRect(
                color = colors.accent,
                topLeft = Offset(radius, centerY - trackHeight / 2f),
                size = Size(span * value, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f),
            )
        }
        drawCircle(color = Color.Black.copy(alpha = 0.18f), radius = radius + 1f, center = Offset(thumbX, centerY + 1f))
        drawCircle(color = if (enabled) Color.White else colors.gray3, radius = radius, center = Offset(thumbX, centerY))
    }
}

@Composable
private fun ColorDivider() {
    val colors = IslandTheme.colors
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
}

@Composable
private fun ColorButton(
    text: String,
    color: Color,
    bold: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()

    Box(
        modifier
            .background(if (pressed) colors.fill else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = color,
                fontSize = 17.sp,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            ),
        )
    }
}
