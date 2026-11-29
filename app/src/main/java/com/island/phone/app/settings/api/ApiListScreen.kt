package com.island.phone.app.settings.api

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.ApiStore

@Composable
fun ApiListScreen(
    onBack: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenKind: (String) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val store = remember { ApiStore(context) }
    val presets by rememberApiPresets(store)
    val bindings by rememberApiBindings(store)
    val kinds = ApiKind.values()

    SettingsPage(title = "API 设置", largeTitle = false, backText = "设置", onBack = onBack) {
        Spacer(Modifier.height(20.dp))
        SettingsGroup {
            SettingsRow(
                title = "预设池",
                value = if (presets.isEmpty()) "" else presets.size.toString(),
                divider = false,
                onClick = onOpenPresets,
            )
        }
        SettingsGap()
        SettingsGroup {
            kinds.forEachIndexed { index, kind ->
                val chosen = presets.firstOrNull { it.id == bindings[kind]?.presetId }
                SettingsRow(
                    title = kind.label,
                    value = if (chosen != null) shortText(presetTitle(chosen)) else "未设置",
                    divider = index < kinds.lastIndex,
                    onClick = { onOpenKind(kind.key) },
                )
            }
        }
    }
}
