package com.island.phone.app.settings.system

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
import com.island.phone.IslandApplication
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.core.theme.IslandTheme
import com.island.phone.system.restartApp
import com.island.phone.system.storage.StorageTools
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosAlertDialog
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.launch

@Composable
fun SystemSettingsScreen(
    onBack: () -> Unit,
    onOpenNotify: () -> Unit,
    onOpenBackground: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenStorage: () -> Unit,
) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var warnSheet by remember { mutableStateOf(false) }
    var confirmSheet by remember { mutableStateOf(false) }
    var doneAlert by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "系统设置", largeTitle = false, backText = "设置", onBack = onBack) {
            Spacer(Modifier.height(20.dp))
            SettingsGroup {
                SettingsRow(title = "系统通知", onClick = onOpenNotify)
                SettingsRow(title = "角色后台活动", divider = false, onClick = onOpenBackground)
            }
            SettingsGap()
            SettingsGroup {
                SettingsRow(title = "备份与迁移", onClick = onOpenBackup)
                SettingsRow(title = "数据与存储", divider = false, onClick = onOpenStorage)
            }
            SettingsGap()
            SettingsGroup {
                SettingsActionRow(
                    title = "清空数据",
                    color = colors.red,
                    enabled = !working,
                    onClick = { warnSheet = true },
                )
            }
        }

        IosActionSheet(
            visible = warnSheet,
            actions = listOf(
                SheetAction(title = "先去备份") {
                    warnSheet = false
                    onOpenBackup()
                },
                SheetAction(title = "继续清空", destructive = true) {
                    warnSheet = false
                    confirmSheet = true
                },
            ),
            cancelText = "取消",
            onDismiss = { warnSheet = false },
        )

        IosActionSheet(
            visible = confirmSheet,
            actions = listOf(
                SheetAction(title = "确认清空，无法恢复", destructive = true) {
                    confirmSheet = false
                    val app = context as IslandApplication
                    scope.launch {
                        working = true
                        StorageTools.clearAll(context, app.database)
                        working = false
                        doneAlert = true
                    }
                },
            ),
            cancelText = "取消",
            onDismiss = { confirmSheet = false },
        )

        IosAlertDialog(
            visible = doneAlert,
            title = "已清空",
            message = "",
            okText = "好",
            onDismiss = {
                doneAlert = false
                restartApp(context)
            },
        )
    }
}
