package com.island.phone.app.settings.system

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.SettingsSwitchRow
import com.island.phone.data.settings.SystemPrefsStore
import kotlinx.coroutines.launch

@Composable
fun SystemNotifyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SystemPrefsStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val on by store.notifyDone.collectAsState(initial = true)
    val tick = rememberResumeTick()
    val allowed = remember(tick) { NotificationManagerCompat.from(context).areNotificationsEnabled() }

    SettingsPage(title = "系统通知", largeTitle = false, backText = "系统设置", onBack = onBack) {
        Spacer(Modifier.height(20.dp))
        SettingsGroup {
            SettingsSwitchRow(title = "回复完成通知", checked = on) { v ->
                scope.launch { store.setNotifyDone(v) }
            }
            SettingsRow(
                title = "系统通知权限",
                value = if (allowed) "已开启" else "已关闭",
                divider = false,
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
            )
        }
    }
}
