package com.island.phone.app.settings.prompt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.island.phone.ai.prompt.PromptGroup
import com.island.phone.ai.prompt.PromptPreset
import com.island.phone.ai.prompt.PromptTask
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.SettingsSwitchRow
import com.island.phone.app.settings.SettingsValueRow
import com.island.phone.app.settings.api.shortText
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.PromptStore
import com.island.phone.ui.dialog.FormField
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosFormDialog
import com.island.phone.ui.dialog.IosLongTextDialog
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.launch

private fun groupLabel(group: PromptGroup): String = when (group) {
    PromptGroup.A -> "静态基础"
    PromptGroup.B -> "每轮动态"
    PromptGroup.C -> "任务指令"
}

private fun taskLabel(key: String?): String =
    if (key == null) "全部" else PromptTask.fromKey(key)?.label ?: key

@Composable
fun PromptModuleScreen(
    presetId: String,
    moduleId: String,
    onBack: () -> Unit,
) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { PromptStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberPromptPresets(store)
    val preset = presets.firstOrNull { it.id == presetId }
    val module = preset?.module(moduleId)

    var nameDialog by remember { mutableStateOf(false) }
    var modelTitleDialog by remember { mutableStateOf(false) }
    var textDialog by remember { mutableStateOf(false) }
    var groupSheet by remember { mutableStateOf(false) }
    var taskSheet by remember { mutableStateOf(false) }
    var deleteSheet by remember { mutableStateOf(false) }

    val save: (PromptPreset) -> Unit = { scope.launch { store.save(it) } }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(
            title = module?.name.orEmpty(),
            largeTitle = false,
            backText = "返回",
            onBack = onBack,
        ) {
            Spacer(Modifier.height(20.dp))
            if (preset != null && module != null) {
                val custom = !module.builtin
                SettingsGroup {
                    SettingsSwitchRow(title = "开启", checked = module.enabled, divider = false) { on ->
                        save(preset.withModule(module.copy(enabled = on)))
                    }
                }
                SettingsGap()
                SettingsGroup {
                    if (custom) {
                        SettingsRow(title = "名称", value = shortText(module.name, 12)) { nameDialog = true }
                    }
                    if (!module.rawBlock) {
                        SettingsRow(
                            title = "发给模型的标题",
                            value = shortText(module.sendTitle, 10),
                        ) { modelTitleDialog = true }
                    }
                    if (module.hasText) {
                        SettingsRow(
                            title = if (module.reads) "说明" else "内容",
                            value = if (module.text.isBlank()) "未填写" else shortText(module.text.replace("\n", " "), 10),
                        ) { textDialog = true }
                    }
                    if (module.reads) {
                        SettingsValueRow(title = "内容", value = "自动生成")
                    }
                    if (custom) {
                        SettingsRow(title = "用于", value = taskLabel(module.task)) { taskSheet = true }
                    }
                    SettingsRow(title = "位置", value = groupLabel(module.group), divider = false) {
                        groupSheet = true
                    }
                }
                SettingsGap()
                SettingsGroup {
                    SettingsActionRow(
                        title = "上移",
                        enabled = preset.canMove(module.id, -1),
                        divider = true,
                    ) { save(preset.moved(module.id, -1)) }
                    SettingsActionRow(
                        title = "下移",
                        enabled = preset.canMove(module.id, 1),
                    ) { save(preset.moved(module.id, 1)) }
                }
                if (custom) {
                    SettingsGap()
                    SettingsGroup {
                        SettingsActionRow(title = "删除模块", color = colors.red) { deleteSheet = true }
                    }
                }
            }
        }

        IosActionSheet(
            visible = groupSheet,
            actions = PromptGroup.values().map { g ->
                SheetAction(title = groupLabel(g), selected = module?.group == g) {
                    groupSheet = false
                    if (preset != null && module != null) save(preset.movedToGroup(module.id, g))
                }
            },
            cancelText = "取消",
            onDismiss = { groupSheet = false },
        )

        IosActionSheet(
            visible = taskSheet,
            actions = listOf(
                SheetAction(title = "全部", selected = module?.task == null) {
                    taskSheet = false
                    if (preset != null && module != null) save(preset.withModule(module.copy(task = null)))
                },
            ) + PromptTask.values().map { t ->
                SheetAction(title = t.label, selected = module?.task == t.key) {
                    taskSheet = false
                    if (preset != null && module != null) save(preset.withModule(module.copy(task = t.key)))
                }
            },
            cancelText = "取消",
            onDismiss = { taskSheet = false },
        )

        IosActionSheet(
            visible = deleteSheet,
            actions = listOf(
                SheetAction(title = "删除模块", destructive = true) {
                    deleteSheet = false
                    onBack()
                    if (preset != null && module != null) save(preset.withoutModule(module.id))
                },
            ),
            cancelText = "取消",
            onDismiss = { deleteSheet = false },
        )

        IosFormDialog(
            visible = nameDialog,
            title = "名称",
            fields = listOf(FormField(label = "名称", maxLength = 30)),
            values = listOf(module?.title.orEmpty()),
            saveText = "保存",
            cancelText = "取消",
            onSave = { v ->
                val text = v.firstOrNull().orEmpty().trim()
                if (preset != null && module != null) save(preset.withModule(module.copy(title = text)))
                nameDialog = false
            },
            onDismiss = { nameDialog = false },
        )

        IosFormDialog(
            visible = modelTitleDialog,
            title = "发给模型的标题",
            fields = listOf(FormField(label = "标题", maxLength = 40)),
            values = listOf(module?.sendTitle.orEmpty()),
            saveText = "保存",
            cancelText = "取消",
            onSave = { v ->
                val text = v.firstOrNull().orEmpty().trim()
                if (preset != null && module != null) {
                    // 留空或和默认的一样，就回到默认
                    val value = if (text.isEmpty() || text == module.defaultSendTitle) null else text
                    save(preset.withModule(module.copy(modelTitle = value)))
                }
                modelTitleDialog = false
            },
            onDismiss = { modelTitleDialog = false },
        )

        IosLongTextDialog(
            visible = textDialog,
            title = module?.name.orEmpty(),
            text = module?.text.orEmpty(),
            maxLength = 8000,
            saveText = "保存",
            cancelText = "取消",
            resetText = if (module?.slot?.hasText == true) "恢复默认" else null,
            onSave = { v ->
                if (preset != null && module != null) save(preset.withModule(module.copy(text = v)))
                textDialog = false
            },
            onReset = {
                val slot = module?.slot
                if (preset != null && module != null && slot != null) {
                    save(preset.withModule(module.copy(text = slot.defaultText)))
                }
                textDialog = false
            },
            onDismiss = { textDialog = false },
        )
    }
}
