package com.island.phone.app.settings.prompt

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.island.phone.ai.prompt.PromptGroup
import com.island.phone.ai.prompt.PromptModule
import com.island.phone.ai.prompt.PromptPreset
import com.island.phone.ai.prompt.PromptStats
import com.island.phone.ai.prompt.WordLimit
import com.island.phone.app.settings.IosSwitch
import com.island.phone.core.theme.IslandTheme
import kotlinx.coroutines.isActive
import kotlin.math.floor

private val RowH = 52.dp
private val HeadH = 40.dp
private val GroupGap = 12.dp
private val TopPad = 4.dp

private fun groupTitle(group: PromptGroup): String = when (group) {
    PromptGroup.A -> "静态基础"
    PromptGroup.B -> "每轮动态"
    PromptGroup.C -> "任务指令"
}

// 条目视图：三组一条长列表，每行有名称、字数、开关；长按拖动排序，可以拖到别的组。
// 所有行高度固定，位置直接算出来，拖动时不需要量每一行。
// 这个视图必须是滚动区域里的第一个子项，这样它的坐标就是内容坐标
@Composable
fun PromptItemsView(
    preset: PromptPreset,
    limits: Map<String, WordLimit>,
    scroll: ScrollState,
    viewportPx: Int,
    onToggle: (PromptModule, Boolean) -> Unit,
    onOpen: (PromptModule) -> Unit,
    onAdd: (PromptGroup) -> Unit,
    onReorder: (PromptPreset) -> Unit,
) {
    val colors = IslandTheme.colors
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val groups = PromptGroup.values()
    val rowPx = with(density) { RowH.toPx() }
    val headPx = with(density) { HeadH.toPx() }
    val gapPx = with(density) { GroupGap.toPx() }
    val topPx = with(density) { TopPad.toPx() }

    val latestPreset by rememberUpdatedState(preset)
    val latestReorder by rememberUpdatedState(onReorder)
    val latestViewport by rememberUpdatedState(viewportPx)

    var working by remember { mutableStateOf<PromptPreset?>(null) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var grab by remember { mutableFloatStateOf(0f) }
    var fingerView by remember { mutableFloatStateOf(0f) }
    val shown = working ?: preset

    fun cardTopOf(p: PromptPreset, index: Int): Float {
        var y = topPx
        for (k in 0 until index) {
            y += headPx + (p.groupModules(groups[k]).size + 1) * rowPx + gapPx
        }
        return y + headPx
    }

    fun naturalTop(p: PromptPreset, id: String): Float {
        val m = p.module(id) ?: return 0f
        val gi = groups.indexOf(m.group)
        val idx = p.groupModules(m.group).indexOfFirst { it.id == id }
        return cardTopOf(p, gi) + idx * rowPx
    }

    fun hit(p: PromptPreset, y: Float): PromptModule? {
        for (gi in groups.indices) {
            val list = p.groupModules(groups[gi])
            val top = cardTopOf(p, gi)
            if (y >= top && y < top + list.size * rowPx) return list[((y - top) / rowPx).toInt()]
        }
        return null
    }

    fun retarget() {
        val id = dragId ?: return
        val p = working ?: return
        val current = p.module(id) ?: return
        val cy = fingerView + scroll.value - grab + rowPx / 2f
        var gi = groups.lastIndex
        for (k in groups.indices) {
            val end = cardTopOf(p, k) + (p.groupModules(groups[k]).size + 1) * rowPx + gapPx / 2f
            if (cy < end) {
                gi = k
                break
            }
        }
        val g = groups[gi]
        val list = p.groupModules(g)
        val top = cardTopOf(p, gi)
        val same = current.group == g
        val maxIdx = if (same) list.size - 1 else list.size
        val idx = floor((cy - top) / rowPx).toInt().coerceIn(0, maxOf(maxIdx, 0))
        val currentIdx = if (same) list.indexOfFirst { it.id == id } else -1
        if (!same || currentIdx != idx) {
            working = p.placed(id, g, idx)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun finish() {
        val w = working
        dragId = null
        if (w != null && w.modules != latestPreset.modules) {
            latestReorder(w)
        } else {
            working = null
        }
    }

    LaunchedEffect(preset) {
        if (dragId == null) working = null
    }

    LaunchedEffect(dragId) {
        if (dragId == null) return@LaunchedEffect
        val edge = with(density) { 80.dp.toPx() }
        while (isActive) {
            val v = fingerView
            val h = latestViewport.toFloat()
            val speed = when {
                v < edge -> -(edge - v) / edge * 24f
                v > h - edge -> (v - (h - edge)) / edge * 24f
                else -> 0f
            }
            if (speed != 0f) {
                val used = scroll.scrollBy(speed)
                if (used != 0f) retarget()
            }
            androidx.compose.runtime.withFrameNanos { }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        val p = latestPreset
                        val m = hit(p, offset.y)
                        if (m != null) {
                            working = p
                            grab = offset.y - naturalTop(p, m.id)
                            fingerView = offset.y - scroll.value
                            dragId = m.id
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onDrag = { change, amount ->
                        if (dragId != null) {
                            change.consume()
                            fingerView += amount.y
                            retarget()
                        }
                    },
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                )
            },
    ) {
        Spacer(Modifier.height(TopPad))
        groups.forEach { g ->
            val list = shown.groupModules(g)
            val holdsDrag = dragId != null && shown.module(dragId.orEmpty())?.group == g
            Column(Modifier.zIndex(if (holdsDrag) 1f else 0f)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(HeadH)
                        .padding(start = 32.dp, end = 32.dp, bottom = 6.dp),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        BasicText(
                            text = groupTitle(g),
                            modifier = Modifier.weight(1f),
                            style = TextStyle(color = colors.secondaryLabel, fontSize = 13.sp),
                        )
                        val on = list.count { it.enabled }
                        val chars = PromptStats.groupChars(shown, g, limits)
                        BasicText(
                            text = "$on/${list.size} · ${chars}字",
                            style = TextStyle(color = colors.secondaryLabel, fontSize = 13.sp),
                        )
                    }
                }
                Column(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .background(colors.groupedCard, RoundedCornerShape(12.dp)),
                ) {
                    list.forEachIndexed { index, m ->
                        key(m.id) {
                            val dragging = m.id == dragId
                            val dragModifier = if (dragging) {
                                Modifier
                                    .zIndex(2f)
                                    .graphicsLayer {
                                        translationY = fingerView + scroll.value - grab - naturalTop(shown, m.id)
                                        shadowElevation = 16f
                                        shape = RoundedCornerShape(12.dp)
                                        clip = false
                                    }
                                    .background(colors.groupedCard, RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                            }
                            ItemRow(
                                module = m,
                                chars = PromptStats.moduleChars(m, limits),
                                first = index == 0,
                                dragging = dragging,
                                dragModifier = dragModifier,
                                onToggle = { on -> onToggle(m, on) },
                                onClick = { onOpen(m) },
                            )
                        }
                    }
                    AddRow(first = list.isEmpty()) { onAdd(g) }
                }
                Spacer(Modifier.height(GroupGap))
            }
        }
    }
}

@Composable
private fun ItemRow(
    module: PromptModule,
    chars: Int,
    first: Boolean,
    dragging: Boolean,
    dragModifier: Modifier,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val top = if (first) 12.dp else 0.dp
    val shape = RoundedCornerShape(topStart = top, topEnd = top)
    val titleColor = if (module.enabled) colors.label else colors.label.copy(alpha = 0.45f)

    Box(
        Modifier
            .fillMaxWidth()
            .height(RowH)
            .then(dragModifier),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(RowH)
                .clip(shape)
                .background(if (pressed && !dragging) colors.fill else Color.Transparent)
                .clickable(interactionSource = source, indication = null, onClick = onClick)
                .padding(start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = module.name,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = titleColor, fontSize = 17.sp),
            )
            BasicText(
                text = if (module.rawBlock) "自动" else "${chars}字",
                maxLines = 1,
                style = TextStyle(color = colors.secondaryLabel, fontSize = 15.sp),
            )
            Spacer(Modifier.width(12.dp))
            IosSwitch(checked = module.enabled, onChange = onToggle)
        }
        if (!dragging) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(colors.separator),
            )
        }
    }
}

@Composable
private fun AddRow(first: Boolean, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val top = if (first) 12.dp else 0.dp
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = 12.dp, bottomEnd = 12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(RowH)
            .clip(shape)
            .background(if (pressed) colors.fill else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "新增条目",
            style = TextStyle(color = colors.accent, fontSize = 17.sp),
        )
    }
}
