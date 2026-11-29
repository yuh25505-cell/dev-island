package com.island.phone.app.settings.api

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
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.ApiStore
import com.island.phone.net.ApiFormat
import com.island.phone.ui.dialog.FormField
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosFormDialog
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.launch

private enum class EditField { NAME, URL, KEY, MODEL }

@Composable
fun ApiPresetEditScreen(
    id: String,
    onBack: () -> Unit,
) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { ApiStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberApiPresets(store)
    val preset = presets.firstOrNull { it.id == id }

    var field by remember { mutableStateOf(EditField.NAME) }
    var dialogOn by remember { mutableStateOf(false) }
    var formatSheet by remember { mutableStateOf(false) }
    var deleteSheet by remember { mutableStateOf(false) }

    val openField: (EditField) -> Unit = {
        field = it
        dialogOn = true
    }
    val fieldLabel = when (field) {
        EditField.NAME -> "名称"
        EditField.URL -> "接口地址"
        EditField.KEY -> "密钥"
        EditField.MODEL -> "模型"
    }
    val fieldMax = when (field) {
        EditField.NAME -> 30
        EditField.URL -> 300
        EditField.KEY -> 300
        EditField.MODEL -> 100
    }
    val fieldValue = when (field) {
        EditField.NAME -> preset?.name
        EditField.URL -> preset?.baseUrl
        EditField.KEY -> preset?.apiKey
        EditField.MODEL -> preset?.model
    }.orEmpty()

    Box(Modifier.fillMaxSize()) {
        SettingsPage(
            title = if (preset != null) presetTitle(preset) else "",
            largeTitle = false,
            backText = "预设池",
            onBack = onBack,
        ) {
            Spacer(Modifier.height(20.dp))
            if (preset != null) {
                SettingsGroup {
                    SettingsRow(title = "名称", value = shortText(presetTitle(preset), 12)) { openField(EditField.NAME) }
                    SettingsRow(title = "格式", value = formatLabel(preset.format)) { formatSheet = true }
                    SettingsRow(
                        title = "接口地址",
                        value = if (preset.baseUrl.isBlank()) {
                            "未填写"
                        } else {
                            shortText(preset.baseUrl.removePrefix("https://").removePrefix("http://"), 14)
                        },
                    ) { openField(EditField.URL) }
                    SettingsRow(title = "密钥", value = if (preset.apiKey.isBlank()) "未填写" else "已填写") {
                        openField(EditField.KEY)
                    }
                    SettingsRow(
                        title = "模型",
                        value = if (preset.model.isBlank()) "未填写" else shortText(preset.model, 14),
                        divider = false,
                    ) { openField(EditField.MODEL) }
                }
                SettingsGap()
                SettingsGroup {
                    SettingsActionRow(title = "删除预设", color = colors.red) { deleteSheet = true }
                }
            }
        }

        IosActionSheet(
            visible = formatSheet,
            actions = ApiFormat.values().map { f ->
                SheetAction(title = formatLabel(f), selected = preset?.format == f) {
                    formatSheet = false
                    if (preset != null) scope.launch { store.savePreset(preset.copy(format = f)) }
                }
            },
            cancelText = "取消",
            onDismiss = { formatSheet = false },
        )

        IosActionSheet(
            visible = deleteSheet,
            actions = listOf(
                SheetAction(title = "删除预设", destructive = true) {
                    deleteSheet = false
                    onBack()
                    scope.launch { store.deletePreset(id) }
                },
            ),
            cancelText = "取消",
            onDismiss = { deleteSheet = false },
        )

        IosFormDialog(
            visible = dialogOn,
            title = fieldLabel,
            fields = listOf(FormField(label = fieldLabel, maxLength = fieldMax)),
            values = listOf(fieldValue),
            saveText = "保存",
            cancelText = "取消",
            onSave = { v ->
                val text = v.firstOrNull().orEmpty().trim()
                if (preset != null) {
                    val updated = when (field) {
                        EditField.NAME -> preset.copy(name = text)
                        EditField.URL -> preset.copy(baseUrl = text)
                        EditField.KEY -> preset.copy(apiKey = text)
                        EditField.MODEL -> preset.copy(model = text)
                    }
                    scope.launch { store.savePreset(updated) }
                }
                dialogOn = false
            },
            onDismiss = { dialogOn = false },
        )
    }
}
