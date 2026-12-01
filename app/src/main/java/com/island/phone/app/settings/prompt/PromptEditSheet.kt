package com.island.phone.app.settings.prompt

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.ai.prompt.PromptModule
import com.island.phone.ai.prompt.PromptPreset
import com.island.phone.ai.prompt.PromptStats
import com.island.phone.ai.prompt.PromptTask
import com.island.phone.ai.prompt.WordVar
import com.island.phone.core.theme.IslandTheme

private const val TEXT_MAX = 8000

// 编辑面板里的草稿：关闭时一次性存回去。撤销先回到「刚才的样子」，再按就一步一步回到更早的版本
private class EditDraft(module: PromptModule) {
    val base = module.text
    val initialSend = module.sendTitle
    var text by mutableStateOf(TextFieldValue(module.text))
    var title by mutableStateOf(module.title)
    var sendTitle by mutableStateOf(module.sendTitle)
    var hist by mutableStateOf(module.history)
    var anchor by mutableStateOf(module.text)
    var popped by mutableStateOf(false)

    val canUndo: Boolean get() = text.text != anchor || hist.isNotEmpty()

    fun undo() {
        if (text.text != anchor) {
            text = TextFieldValue(anchor, TextRange(anchor.length))
        } else if (hist.isNotEmpty()) {
            val back = hist.last()
            hist = hist.dropLast(1)
            text = TextFieldValue(back, TextRange(back.length))
            anchor = back
            popped = true
        }
    }

    fun insert(piece: String) {
        val t = text.text
        val start = text.selection.min
        val end = text.selection.max
        val next = t.replaceRange(start, end, piece)
        if (next.length <= TEXT_MAX) text = TextFieldValue(next, TextRange(start + piece.length))
    }

    fun build(m: PromptModule): PromptModule {
        var u = m
        if (!m.builtin) u = u.copy(title = title.trim())
        if (m.hasText) {
            val changed = text.text != base
            if (changed || popped) {
                val next = when {
                    popped -> hist
                    hist.lastOrNull() == base -> hist
                    else -> (hist + base).takeLast(PromptStats.HISTORY_MAX)
                }
                u = u.copy(text = text.text, history = next)
            }
        }
        if (!m.rawBlock && sendTitle != initialSend) {
            val t = sendTitle.trim()
            u = u.copy(modelTitle = if (t.isEmpty() || t == u.defaultSendTitle) null else t)
        }
        return u
    }
}

// 点一行条目弹出的编辑弹窗（苹果样式，屏幕居中）。moduleId 为空就是关着
// 收起弹窗（点「完成」、点空白处、返回）都会自动保存改动
@Composable
fun PromptEditSheet(
    preset: PromptPreset,
    moduleId: String?,
    onSave: (PromptPreset) -> Unit,
    onClose: () -> Unit,
) {
    val colors = IslandTheme.colors
    val focus = LocalFocusManager.current
    val holder = remember { intArrayOf(0) }
    val session = remember(moduleId) { if (moduleId != null) ++holder[0] else holder[0] }
    val last = remember { arrayOfNulls<String>(1) }
    if (moduleId != null) last[0] = moduleId
    val module = last[0]?.let { preset.module(it) }
    val visible = moduleId != null && module != null

    val draft = if (module != null) remember(session, module.id) { EditDraft(module) } else null

    val saveAndClose: () -> Unit = {
        focus.clearFocus()
        if (module != null && draft != null) {
            val updated = draft.build(module)
            if (updated != module) onSave(preset.withModule(updated))
        }
        onClose()
    }

    BackHandler(enabled = visible, onBack = saveAndClose)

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
                        onClick = saveAndClose,
                    ),
            )
        }

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            val bodyMax = (maxHeight - 130.dp).coerceAtLeast(160.dp)
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 1.1f),
                exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.96f),
            ) {
                Column(
                    Modifier
                        .padding(horizontal = 20.dp)
                        .widthIn(max = 400.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.secondaryBackground)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Box(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = module?.name.orEmpty(),
                            maxLines = 1,
                            style = TextStyle(
                                color = colors.label,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }

                    Column(
                        Modifier
                            .heightIn(max = bodyMax)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (module != null && draft != null) {
                            EditBody(
                                module = module,
                                draft = draft,
                                onTask = { key ->
                                    onSave(preset.withModule(module.copy(task = key)))
                                },
                                onDelete = {
                                    onSave(preset.withoutModule(module.id))
                                    onClose()
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    DialogDivider()
                    Row(Modifier.fillMaxWidth().height(48.dp)) {
                        DialogButton(
                            text = "撤销",
                            enabled = draft?.canUndo == true,
                            bold = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) { draft?.undo() }
                        Box(Modifier.width(0.5.dp).fillMaxHeight().background(colors.separator))
                        DialogButton(
                            text = "完成",
                            enabled = true,
                            bold = true,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = saveAndClose,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditBody(
    module: PromptModule,
    draft: EditDraft,
    onTask: (String?) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = IslandTheme.colors
    val custom = !module.builtin
    var confirmDelete by remember { mutableStateOf(false) }

    if (custom || !module.rawBlock) {
        FieldCard {
            if (custom) {
                FieldRow(label = "名称", value = draft.title, divider = !module.rawBlock) {
                    if (it.length <= 30) draft.title = it
                }
            }
            if (!module.rawBlock) {
                FieldRow(label = "发给模型的标题", value = draft.sendTitle, divider = false) {
                    if (it.length <= 40) draft.sendTitle = it
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (module.hasText) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp)) {
            BasicText(
                text = if (module.reads) "说明" else "内容",
                modifier = Modifier.weight(1f),
                style = TextStyle(color = colors.secondaryLabel, fontSize = 13.sp),
            )
            BasicText(
                text = "${draft.text.text.length}字",
                style = TextStyle(color = colors.secondaryLabel, fontSize = 13.sp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.tertiaryBackground)
                .heightIn(min = 160.dp),
        ) {
            BasicTextField(
                value = draft.text,
                onValueChange = { if (it.text.length <= TEXT_MAX) draft.text = it },
                textStyle = TextStyle(color = colors.label, fontSize = 16.sp, lineHeight = 22.sp),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp)
                    .padding(12.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip("角色名", false) { draft.insert("{{char}}") }
            Chip("我的名字", false) { draft.insert("{{user}}") }
            WordVar.values().forEach { v ->
                Chip(v.token, false) { draft.insert("{{" + v.token + "}}") }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (module.reads) {
        FieldCard {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "内容",
                    modifier = Modifier.weight(1f),
                    style = TextStyle(color = colors.label, fontSize = 17.sp),
                )
                BasicText(
                    text = "自动生成",
                    style = TextStyle(color = colors.secondaryLabel, fontSize = 17.sp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (custom) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp)) {
            BasicText(
                text = "用于",
                style = TextStyle(color = colors.secondaryLabel, fontSize = 13.sp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip("全部", module.task == null) { onTask(null) }
            PromptTask.values().forEach { t ->
                Chip(t.label, module.task == t.key) { onTask(t.key) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (module.builtin && module.hasText) {
        FieldCard {
            ActionRow(text = "恢复该条默认", color = colors.red) {
                val slot = module.slot
                if (slot != null) {
                    draft.text = TextFieldValue(slot.defaultText, TextRange(slot.defaultText.length))
                    draft.sendTitle = module.defaultSendTitle
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
    if (custom) {
        FieldCard {
            ActionRow(text = if (confirmDelete) "确认删除条目" else "删除条目", color = colors.red) {
                if (confirmDelete) onDelete() else confirmDelete = true
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun FieldCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val colors = IslandTheme.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.tertiaryBackground),
        content = content,
    )
}

@Composable
private fun FieldRow(label: String, value: String, divider: Boolean, onChange: (String) -> Unit) {
    val colors = IslandTheme.colors
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(text = label, maxLines = 1, style = TextStyle(color = colors.label, fontSize = 17.sp))
            Spacer(Modifier.width(16.dp))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.secondaryLabel, fontSize = 17.sp, textAlign = TextAlign.End),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.weight(1f),
            )
        }
        if (divider) {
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
private fun ActionRow(text: String, color: Color, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(if (pressed) colors.fill else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = text, style = TextStyle(color = color, fontSize = 17.sp))
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val bg = when {
        selected -> colors.accent.copy(alpha = 0.18f)
        pressed -> colors.fill
        else -> colors.tertiaryBackground
    }
    Box(
        Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(bg)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            maxLines = 1,
            style = TextStyle(
                color = colors.accent,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
        )
    }
}

@Composable
private fun DialogDivider() {
    val colors = IslandTheme.colors
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
}

@Composable
private fun DialogButton(
    text: String,
    enabled: Boolean,
    bold: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .background(if (pressed && enabled) colors.fill else Color.Transparent)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = if (enabled) colors.accent else colors.accent.copy(alpha = 0.35f),
                fontSize = 17.sp,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            ),
        )
    }
}
