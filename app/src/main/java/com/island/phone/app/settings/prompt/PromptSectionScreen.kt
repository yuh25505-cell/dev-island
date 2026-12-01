package com.island.phone.app.settings.prompt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.island.phone.ai.prompt.PromptGroup
import com.island.phone.ai.prompt.PromptModule
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.api.shortText
import com.island.phone.data.settings.PromptStore
import kotlinx.coroutines.launch
import java.util.UUID

// section 是 A（静态基础）、B（每轮动态）或 C（任务指令）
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

    val group = when (section) {
        "A" -> PromptGroup.A
        "B" -> PromptGroup.B
        else -> PromptGroup.C
    }
    val title = when (group) {
        PromptGroup.A -> "静态基础"
        PromptGroup.B -> "每轮动态"
        PromptGroup.C -> "任务指令"
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(
            title = title,
            largeTitle = false,
            backText = shortText(preset?.displayName.orEmpty(), 6),
            onBack = onBack,
        ) {
            Spacer(Modifier.height(20.dp))
            if (preset != null) {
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
}
