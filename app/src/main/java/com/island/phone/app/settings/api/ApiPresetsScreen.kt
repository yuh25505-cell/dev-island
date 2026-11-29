package com.island.phone.app.settings.api

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.ApiPreset
import com.island.phone.data.settings.ApiStore
import com.island.phone.net.ApiFormat
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun ApiPresetsScreen(
    onBack: () -> Unit,
    onOpenEdit: (String) -> Unit,
) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { ApiStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberApiPresets(store)

    SettingsPage(title = "预设池", largeTitle = false, backText = "API 设置", onBack = onBack) {
        Spacer(Modifier.height(20.dp))
        if (presets.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "还没有预设",
                    style = TextStyle(color = colors.secondaryLabel, fontSize = 17.sp),
                )
            }
        } else {
            SettingsGroup {
                presets.forEachIndexed { index, p ->
                    SettingsRow(
                        title = presetTitle(p),
                        value = shortText(p.model, 12),
                        divider = index < presets.lastIndex,
                        onClick = { onOpenEdit(p.id) },
                    )
                }
            }
            SettingsGap()
        }
        SettingsGroup {
            SettingsActionRow(title = "新建预设") {
                val id = UUID.randomUUID().toString()
                scope.launch {
                    store.savePreset(ApiPreset(id, "新预设", ApiFormat.OPENAI, "", "", ""))
                    onOpenEdit(id)
                }
            }
        }
    }
}
