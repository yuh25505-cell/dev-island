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
import com.island.phone.ai.prompt.PromptModule
import com.island.phone.ai.prompt.PromptTask
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.api.shortText
import com.island.phone.data.settings.PromptStore
import com.island.phone.ui.dialog.IosLongTextDialog
import kotlinx.coroutines.launch
import java.util.UUID

// section 是 A（静态基础）、B（每轮动态）或 C（任务预设）
@Composable
fun PromptSectionScreen(
    presetId: String,
    section: String,
    onBack: () -> Unit,
    onOpenModule: (String) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val store = remember { PromptStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberPromptPresets(store)
    val preset = presets.firstOrNull { it.id == presetId }

    var taskKey by remember { mutableStateOf(PromptTask.CHAT) }
    var taskDialog by remember { mutableStateOf(false) }

    val title = when (section) {
        "A" -> "静态基础"
        "B" -> "每轮动态"
        else -> "任务预设"
    }
    val group = if (section == "B") PromptGroup.B else PromptGroup.A
    val taskText = if (preset != null) (preset.tasks[taskKey.key] ?: taskKey.defaultText) else ""

    Box(Modifier.fillMaxSize()) {
        SettingsPage(
            title = title,
            largeTitle = false,
            backText = shortText(preset?.displayName.orEmpty(), 6),
            onBack = onBack,
        ) {
            Spacer(Modifier.height(20.dp))
            if (preset != null) {
                if (section == "C") {
                    val tasks = PromptTask.values()
                    SettingsGroup {
                        tasks.forEachIndexed { index, t ->
                            val filled = (preset.tasks[t.key] ?: t.defaultText).isNotBlank()
                            SettingsRow(
                                title = t.label,
                                value = if (filled) "已设置" else "未设置",
                                divider = index < tasks.lastIndex,
                            ) {
                                taskKey = t
                                taskDialog = true
                            }
                        }
                    }
                } else {
                    val list = preset.groupModules(group)
                    SettingsGroup {
                        list.forEachIndexed { index, m ->
                            SettingsRow(
                                title = m.name,
                                value = if (m.enabled) "开" else "关",
                                divider = index < list.lastIndex,
                            ) { onOpenModule(m.id) }
                        }
                    }
                    SettingsGap()
                    SettingsGroup {
                        SettingsActionRow(title = "新增模块") {
                            val m = PromptModule(
                                id = UUID.randomUUID().toString(),
                                slot = null,
                                group = group,
                                title = "新模块",
                                enabled = true,
                                text = "",
                            )
                            scope.launch {
                                store.save(preset.copy(modules = preset.modules + m))
                                onOpenModule(m.id)
                            }
                        }
                    }
                }
            }
        }

        IosLongTextDialog(
            visible = taskDialog,
            title = taskKey.label,
            text = taskText,
            maxLength = 8000,
            saveText = "保存",
            cancelText = "取消",
            resetText = "恢复默认",
            onSave = { v ->
                if (preset != null) {
                    val map = preset.tasks.toMutableMap()
                    if (v.trim() == taskKey.defaultText.trim()) {
                        map.remove(taskKey.key)
                    } else {
                        map[taskKey.key] = v
                    }
                    scope.launch { store.save(preset.copy(tasks = map)) }
                }
                taskDialog = false
            },
            onReset = {
                if (preset != null) {
                    val map = preset.tasks.toMutableMap()
                    map.remove(taskKey.key)
                    scope.launch { store.save(preset.copy(tasks = map)) }
                }
                taskDialog = false
            },
            onDismiss = { taskDialog = false },
        )
    }
}
