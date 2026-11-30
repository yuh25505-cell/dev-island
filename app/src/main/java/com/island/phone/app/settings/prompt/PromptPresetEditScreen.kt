package com.island.phone.app.settings.prompt

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.island.phone.ai.prompt.DEFAULT_PRESET_ID
import com.island.phone.ai.prompt.PromptDefaults
import com.island.phone.ai.prompt.PromptGroup
import com.island.phone.ai.prompt.PromptTask
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.api.shortText
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.PromptStore
import com.island.phone.data.settings.PromptTransfer
import com.island.phone.ui.dialog.FormField
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosFormDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun PromptPresetEditScreen(
    id: String,
    onBack: () -> Unit,
    onOpenSection: (String) -> Unit,
    onOpenPreview: () -> Unit,
) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { PromptStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberPromptPresets(store)
    val preset = presets.firstOrNull { it.id == id }
    val isDefault = id == DEFAULT_PRESET_ID

    var nameDialog by remember { mutableStateOf(false) }
    var confirmSheet by remember { mutableStateOf(false) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }

    val showToast: (String) -> Unit = {
        toastText = it
        toastOn = true
    }

    val exportPick = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val p = preset
        if (uri != null && p != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val out = context.contentResolver.openOutputStream(uri) ?: error("cannot open")
                        out.use { it.write(PromptTransfer.export(p).toByteArray(Charsets.UTF_8)) }
                    }.isSuccess
                }
                showToast(if (ok) "已导出" else "导出失败")
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(
            title = preset?.displayName.orEmpty(),
            largeTitle = false,
            backText = "预设",
            onBack = onBack,
        ) {
            Spacer(Modifier.height(20.dp))
            if (preset != null) {
                val groupA = preset.groupModules(PromptGroup.A)
                val groupB = preset.groupModules(PromptGroup.B)
                val taskFilled = PromptTask.values().count {
                    (preset.tasks[it.key] ?: it.defaultText).isNotBlank()
                }
                SettingsGroup {
                    SettingsRow(title = "名称", value = shortText(preset.displayName, 12), divider = false) {
                        nameDialog = true
                    }
                }
                SettingsGap()
                SettingsGroup {
                    SettingsRow(
                        title = "静态基础",
                        value = "${groupA.count { it.enabled }}/${groupA.size}",
                    ) { onOpenSection("A") }
                    SettingsRow(
                        title = "每轮动态",
                        value = "${groupB.count { it.enabled }}/${groupB.size}",
                    ) { onOpenSection("B") }
                    SettingsRow(
                        title = "任务预设",
                        value = "$taskFilled/${PromptTask.values().size}",
                        divider = false,
                    ) { onOpenSection("C") }
                }
                SettingsGap()
                SettingsGroup {
                    SettingsRow(title = "预览拼装结果", divider = false) { onOpenPreview() }
                }
                SettingsGap()
                SettingsGroup {
                    SettingsActionRow(title = "复制预设", divider = true) {
                        scope.launch {
                            store.save(
                                preset.copy(
                                    id = UUID.randomUUID().toString(),
                                    name = preset.displayName + " 副本",
                                ),
                            )
                            showToast("已复制")
                        }
                    }
                    SettingsActionRow(title = "导出预设") {
                        val safe = preset.displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                        exportPick.launch("island-prompt-$safe.json")
                    }
                }
                SettingsGap()
                SettingsGroup {
                    SettingsActionRow(
                        title = if (isDefault) "恢复默认" else "删除预设",
                        color = colors.red,
                    ) { confirmSheet = true }
                }
            }
        }

        IosActionSheet(
            visible = confirmSheet,
            actions = listOf(
                SheetAction(title = if (isDefault) "恢复默认" else "删除预设", destructive = true) {
                    confirmSheet = false
                    if (isDefault) {
                        scope.launch { store.save(PromptDefaults.preset()) }
                    } else {
                        onBack()
                        scope.launch { store.delete(id) }
                    }
                },
            ),
            cancelText = "取消",
            onDismiss = { confirmSheet = false },
        )

        IosFormDialog(
            visible = nameDialog,
            title = "名称",
            fields = listOf(FormField(label = "名称", maxLength = 30)),
            values = listOf(preset?.name.orEmpty()),
            saveText = "保存",
            cancelText = "取消",
            onSave = { v ->
                val text = v.firstOrNull().orEmpty().trim()
                if (preset != null) scope.launch { store.save(preset.copy(name = text)) }
                nameDialog = false
            },
            onDismiss = { nameDialog = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}
