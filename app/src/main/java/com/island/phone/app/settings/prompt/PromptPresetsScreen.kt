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
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.api.shortText
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.PromptStore
import com.island.phone.data.settings.PromptTransfer
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosAlertDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun PromptPresetsScreen(
    onBack: () -> Unit,
    onOpenEdit: (String) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val store = remember { PromptStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberPromptPresets(store)
    val selection by rememberPromptSelection(store)
    val kinds = remember { ApiKind.values().filter { it.chatLike } }

    var pickKind by remember { mutableStateOf<ApiKind?>(null) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    var alertOn by remember { mutableStateOf(false) }

    val importPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val count = withContext(Dispatchers.IO) {
                    runCatching {
                        val input = context.contentResolver.openInputStream(uri) ?: error("cannot open")
                        val raw = input.use { String(it.readBytes(), Charsets.UTF_8) }
                        val list = PromptTransfer.parse(raw)
                        if (list == null) -1 else store.importPresets(list)
                    }.getOrDefault(-1)
                }
                if (count < 0) {
                    alertOn = true
                } else {
                    toastText = "已导入 $count 个预设"
                    toastOn = true
                }
            }
        }
    }

    val currentId = pickKind?.let { selection[it] } ?: DEFAULT_PRESET_ID

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "预设", largeTitle = false, backText = "设置", onBack = onBack) {
            Spacer(Modifier.height(20.dp))
            SettingsGroup {
                kinds.forEachIndexed { index, kind ->
                    val chosen = presets.firstOrNull { it.id == selection[kind] }
                        ?: presets.firstOrNull { it.id == DEFAULT_PRESET_ID }
                    SettingsRow(
                        title = kind.label,
                        value = shortText(chosen?.displayName.orEmpty(), 10),
                        divider = index < kinds.lastIndex,
                    ) { pickKind = kind }
                }
            }
            SettingsGap()
            SettingsGroup {
                presets.forEachIndexed { index, p ->
                    SettingsRow(
                        title = p.displayName,
                        divider = index < presets.lastIndex,
                    ) { onOpenEdit(p.id) }
                }
            }
            SettingsGap()
            SettingsGroup {
                SettingsActionRow(title = "新建预设", divider = true) {
                    val id = UUID.randomUUID().toString()
                    scope.launch {
                        store.save(PromptDefaults.fresh(id, "新预设"))
                        onOpenEdit(id)
                    }
                }
                SettingsActionRow(title = "导入预设") {
                    importPick.launch(arrayOf("*/*"))
                }
            }
        }

        IosActionSheet(
            visible = pickKind != null,
            actions = presets.map { p ->
                SheetAction(title = p.displayName, selected = p.id == currentId) {
                    val kind = pickKind
                    pickKind = null
                    if (kind != null) scope.launch { store.select(kind, p.id) }
                }
            },
            cancelText = "取消",
            onDismiss = { pickKind = null },
        )

        IosAlertDialog(
            visible = alertOn,
            title = "导入失败",
            message = "这不是岛屿机的预设文件",
            okText = "好",
            onDismiss = { alertOn = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}
