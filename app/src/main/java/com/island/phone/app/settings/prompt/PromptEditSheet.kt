package com.island.phone.app.settings.prompt

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.SettingsValueRow
import com.island.phone.core.theme.IslandTheme
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosSheet
import com.island.phone.ui.dialog.IosSheetState
import com.island.phone.ui.dialog.SheetAction
import com.island.phone.ui.dialog.rememberIosSheetState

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

private fun taskLabel(key: String?): String =
    if (key == null) "全部" else PromptTask.fromKey(key)?.label ?: key

// 点一行条目弹出的编辑面板（苹果样式底部卡片页）。moduleId 为空就是关着
// 收起面板（点「完成」、下拉、返回）都会自动保存改动
@Composable
fun PromptEditSheet(
    preset: PromptPreset,
    moduleId: String?,
    onSave: (PromptPreset) -> Unit,
    onClose: () -> Unit,
) {
    val colors = IslandTheme.colors
    val holder = remember { intArrayOf(0) }
    val session = remember(moduleId) { if (moduleId != null) ++holder[0] else holder[0] }
    val last = remember { arrayOfNulls<String>(1) }
    if (moduleId != null) last[0] = moduleId
    val module = last[0]?.let { preset.module(it) }
    val visible = moduleId != null && module != null
    val sheetState = rememberIosSheetState()
    var taskSheet by remember { mutableStateOf(false) }
    var deleteSheet by remember { mutableStateOf(false) }

    val draft = if (module != null) remember(session, module.id) { EditDraft(module) } else null

    val saveAndClose: () -> Unit = {
        if (module != null && draft != null) {
            val updated = draft.build(module)
            if (updated != module) onSave(preset.withModule(updated))
        }
        onClose()
    }

    IosSheet(
        visible = visible,
        onDismiss = saveAndClose,
        state = sheetState,
        header = {
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SheetTextButton(
                    text = "撤销",
                    enabled = draft?.canUndo == true,
                    bold = false,
                ) { draft?.undo() }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BasicText(
                        text = module?.name.orEmpty(),
                        maxLines = 1,
                        style = TextStyle(
                            color = colors.label,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                SheetTextButton(text = "完成", enabled = true, bold = true, onClick = saveAndClose)
            }
        },
    ) {
        if (module != null && draft != null) {
            EditBody(module, draft, sheetState, onTask = { taskSheet = true }, onDelete = { deleteSheet = true })
        }
    }

    IosActionSheet(
        visible = taskSheet,
        actions = listOf(
            SheetAction(title = "全部", selected = module?.task == null) {
                taskSheet = false
                if (module != null) onSave(preset.withModule(module.copy(task = null)))
            },
        ) + PromptTask.values().map { t ->
            SheetAction(title = t.label, selected = module?.task == t.key) {
                taskSheet = false
                if (module != null) onSave(preset.withModule(module.copy(task = t.key)))
            }
        },
        cancelText = "取消",
        onDismiss = { taskSheet = false },
    )

    IosActionSheet(
        visible = deleteSheet,
        actions = listOf(
            SheetAction(title = "删除条目", destructive = true) {
                deleteSheet = false
                if (module != null) onSave(preset.withoutModule(module.id))
                onClose()
            },
        ),
        cancelText = "取消",
        onDismiss = { deleteSheet = false },
    )
}

@Composable
private fun EditBody(
    module: PromptModule,
    draft: EditDraft,
    sheetState: IosSheetState,
    onTask: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = IslandTheme.colors
    val custom = !module.builtin

    Spacer(Modifier.height(8.dp))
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
        Spacer(Modifier.height(20.dp))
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
                .clip(RoundedCornerShape(12.dp))
                .background(colors.groupedCard)
                .heightIn(min = 200.dp),
        ) {
            BasicTextField(
                value = draft.text,
                onValueChange = { if (it.text.length <= TEXT_MAX) draft.text = it },
                textStyle = TextStyle(color = colors.label, fontSize = 16.sp, lineHeight = 22.sp),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp)
                    .padding(14.dp)
                    .onFocusChanged { if (it.isFocused) sheetState.expand() },
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InsertChip("角色名") { draft.insert("{{char}}") }
            InsertChip("我的名字") { draft.insert("{{user}}") }
            WordVar.values().forEach { v ->
                InsertChip(v.token) { draft.insert("{{" + v.token + "}}") }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (module.reads) {
        SettingsGroup {
            SettingsValueRow(title = "内容", value = "自动生成", divider = false)
        }
        Spacer(Modifier.height(20.dp))
    }

    if (custom) {
        SettingsGroup {
            SettingsRow(title = "用于", value = taskLabel(module.task), divider = false) { onTask() }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (module.builtin && module.hasText) {
        SettingsGroup {
            SettingsActionRow(title = "恢复该条默认", color = colors.red) {
                val slot = module.slot
                if (slot != null) {
                    draft.text = TextFieldValue(slot.defaultText, TextRange(slot.defaultText.length))
                    draft.sendTitle = module.defaultSendTitle
                }
            }
        }
    }
    if (custom) {
        SettingsGroup {
            SettingsActionRow(title = "删除条目", color = colors.red) { onDelete() }
        }
    }
}

@Composable
private fun FieldCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val colors = IslandTheme.colors
    androidx.compose.foundation.layout.Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.groupedCard),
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
private fun InsertChip(text: String, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (pressed) colors.fill else colors.groupedCard)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = text, maxLines = 1, style = TextStyle(color = colors.accent, fontSize = 15.sp))
    }
}

@Composable
private fun SheetTextButton(text: String, enabled: Boolean, bold: Boolean, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = if (!enabled) colors.accent.copy(alpha = 0.35f) else if (pressed) colors.accent.copy(alpha = 0.4f) else colors.accent,
                fontSize = 17.sp,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            ),
        )
    }
}
