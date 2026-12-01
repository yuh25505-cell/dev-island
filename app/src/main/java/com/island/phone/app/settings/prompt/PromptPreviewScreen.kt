package com.island.phone.app.settings.prompt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.ai.prompt.PromptAssembler
import com.island.phone.ai.prompt.PromptTask
import com.island.phone.ai.prompt.WordLimit
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.SettingsSwitchRow
import com.island.phone.app.settings.api.shortText
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.PromptStore
import com.island.phone.data.settings.WordCountStore
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.SheetAction

@Composable
fun PromptPreviewScreen(
    presetId: String,
    onBack: () -> Unit,
) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { PromptStore(context) }
    val wordStore = remember { WordCountStore(context) }
    val presets by rememberPromptPresets(store)
    val wordLimits by wordStore.limits.collectAsState(initial = emptyMap<String, WordLimit>())
    val preset = presets.firstOrNull { it.id == presetId }

    var sample by remember { mutableStateOf(true) }
    var task by remember { mutableStateOf(PromptTask.CHAT) }
    var taskSheet by remember { mutableStateOf(false) }

    val shown = if (preset != null) {
        val blocks = if (sample) PromptAssembler.sampleBlocks() else emptyMap()
        PromptAssembler.assemble(preset, blocks, task, wordLimits).text.ifBlank { "空" }
    } else {
        ""
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(
            title = "预览拼装结果",
            largeTitle = false,
            backText = shortText(preset?.displayName.orEmpty(), 6),
            onBack = onBack,
        ) {
            Spacer(Modifier.height(20.dp))
            if (preset != null) {
                SettingsGroup {
                    SettingsSwitchRow(title = "填入示例内容", checked = sample) { sample = it }
                    SettingsRow(title = "任务", value = task.label, divider = false) { taskSheet = true }
                }
                SettingsGap()
                Box(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.groupedCard)
                        .padding(16.dp),
                ) {
                    SelectionContainer {
                        BasicText(
                            text = shown,
                            style = TextStyle(color = colors.label, fontSize = 14.sp, lineHeight = 20.sp),
                        )
                    }
                }
            }
        }

        IosActionSheet(
            visible = taskSheet,
            actions = PromptTask.values().map { t ->
                SheetAction(title = t.label, selected = t == task) {
                    task = t
                    taskSheet = false
                }
            },
            cancelText = "取消",
            onDismiss = { taskSheet = false },
        )
    }
}
