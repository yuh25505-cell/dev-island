package com.island.phone.app.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.core.theme.IslandTheme
import com.island.phone.ui.image.SourceImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class SettingsGlyph { DAY_NIGHT, API, GEAR }

fun settingsDisplayName(raw: String): String = raw.ifBlank { "岛民" }

@Composable
fun SettingsPage(
    title: String,
    largeTitle: Boolean,
    backText: String? = null,
    onBack: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = IslandTheme.colors
    val scroll = rememberScrollState()
    val density = LocalDensity.current.density
    val progress = if (largeTitle) ((scroll.value / density - 34f) / 14f).coerceIn(0f, 1f) else 1f

    Box(Modifier.fillMaxSize().background(colors.groupedBackground)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(44.dp))
            if (largeTitle) {
                BasicText(
                    text = title,
                    modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 12.dp),
                    style = TextStyle(
                        color = colors.label,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
            content()
            Spacer(Modifier.height(32.dp))
        }

        Box(
            Modifier
                .fillMaxWidth()
                .background(colors.groupedBackground.copy(alpha = progress))
                .statusBarsPadding()
                .height(44.dp),
        ) {
            if (largeTitle) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .alpha(progress)
                        .background(colors.separator),
                )
            }
            Box(Modifier.fillMaxSize().alpha(progress), contentAlignment = Alignment.Center) {
                BasicText(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = colors.label,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
            if (backText != null) {
                BackButton(text = backText, onClick = onBack, modifier = Modifier.align(Alignment.CenterStart))
            }
        }
    }
}

@Composable
private fun BackButton(text: String, onClick: () -> Unit, modifier: Modifier) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier
            .height(44.dp)
            .alpha(if (pressed) 0.4f else 1f)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 12.dp, height = 20.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.9f, size.height * 0.05f)
                lineTo(size.width * 0.1f, size.height * 0.5f)
                lineTo(size.width * 0.9f, size.height * 0.95f)
            }
            drawPath(
                path = path,
                color = colors.accent,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        Spacer(Modifier.width(6.dp))
        BasicText(text = text, style = TextStyle(color = colors.accent, fontSize = 17.sp))
    }
}

@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    val colors = IslandTheme.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.groupedCard),
        content = content,
    )
}

@Composable
fun SettingsGap() {
    Spacer(Modifier.height(30.dp))
}

@Composable
fun SettingsRow(
    title: String,
    value: String = "",
    glyph: SettingsGlyph? = null,
    tint: Color = Color.Unspecified,
    divider: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()

    Box(
        Modifier
            .fillMaxWidth()
            .background(if (pressed) colors.fill else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (glyph != null) 52.dp else 44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) {
                SettingsIconTile(glyph, tint)
                Spacer(Modifier.width(14.dp))
            }
            BasicText(
                text = title,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = colors.label, fontSize = 17.sp),
            )
            if (value.isNotEmpty()) {
                BasicText(
                    text = value,
                    maxLines = 1,
                    style = TextStyle(color = colors.secondaryLabel, fontSize = 17.sp),
                )
                Spacer(Modifier.width(8.dp))
            }
            SettingsChevron()
        }
        if (divider) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = if (glyph != null) 60.dp else 16.dp)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(colors.separator),
            )
        }
    }
}

@Composable
fun SettingsChevron() {
    val color = IslandTheme.colors.gray3
    Canvas(Modifier.size(width = 8.dp, height = 14.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.1f, size.height * 0.04f)
            lineTo(size.width * 0.9f, size.height * 0.5f)
            lineTo(size.width * 0.1f, size.height * 0.96f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun SettingsIconTile(glyph: SettingsGlyph, color: Color) {
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp)) { drawGlyph(glyph) }
    }
}

private fun DrawScope.drawGlyph(glyph: SettingsGlyph) {
    val w = size.width
    val h = size.height
    val stroke = 1.7.dp.toPx()
    val white = Color.White
    when (glyph) {
        SettingsGlyph.DAY_NIGHT -> {
            val r = w / 2f - stroke / 2f
            drawCircle(color = white, radius = r, style = Stroke(width = stroke))
            drawArc(
                color = white,
                startAngle = 90f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(r * 2f, r * 2f),
            )
        }
        SettingsGlyph.API -> {
            drawLine(white, Offset(w * 0.36f, h * 0.24f), Offset(w * 0.1f, h * 0.5f), stroke, StrokeCap.Round)
            drawLine(white, Offset(w * 0.1f, h * 0.5f), Offset(w * 0.36f, h * 0.76f), stroke, StrokeCap.Round)
            drawLine(white, Offset(w * 0.64f, h * 0.24f), Offset(w * 0.9f, h * 0.5f), stroke, StrokeCap.Round)
            drawLine(white, Offset(w * 0.9f, h * 0.5f), Offset(w * 0.64f, h * 0.76f), stroke, StrokeCap.Round)
            drawLine(white, Offset(w * 0.58f, h * 0.18f), Offset(w * 0.42f, h * 0.82f), stroke, StrokeCap.Round)
        }
        SettingsGlyph.GEAR -> {
            val c = Offset(w / 2f, h / 2f)
            drawCircle(color = white, radius = w * 0.26f, center = c, style = Stroke(width = stroke))
            for (i in 0 until 8) {
                val a = (i * 45f) * (PI.toFloat() / 180f)
                val dx = cos(a)
                val dy = sin(a)
                drawLine(
                    color = white,
                    start = Offset(c.x + dx * w * 0.36f, c.y + dy * w * 0.36f),
                    end = Offset(c.x + dx * w * 0.47f, c.y + dy * w * 0.47f),
                    strokeWidth = stroke * 1.5f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
fun AvatarCircle(source: String, name: String, size: Dp, modifier: Modifier = Modifier) {
    val colors = IslandTheme.colors
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.fill),
        contentAlignment = Alignment.Center,
    ) {
        if (source.isNotBlank()) {
            SourceImage(source, Modifier.fillMaxSize())
        } else {
            BasicText(
                text = name.take(1),
                style = TextStyle(
                    color = colors.secondaryLabel,
                    fontSize = (size.value * 0.42f).sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}
