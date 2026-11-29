package com.island.phone.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.R
import com.island.phone.core.theme.IslandTheme
import com.island.phone.core.theme.ThemeMode
import com.island.phone.data.settings.SettingsStore
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@Composable
fun SettingsScreen(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenApi: () -> Unit,
) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { SettingsStore(context) }
    val name by store.userName.collectAsState(initial = remember { runBlocking { store.userName.first() } })
    val avatar by store.userAvatar.collectAsState(initial = remember { runBlocking { store.userAvatar.first() } })
    var themeSheet by remember { mutableStateOf(false) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    val soon: () -> Unit = {
        toastText = "下一次更新开放"
        toastOn = true
    }
    val shownName = settingsDisplayName(name)

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "设置", largeTitle = true) {
            SettingsGroup {
                AccountCardRow(avatar = avatar, name = shownName, onClick = onOpenAccount)
            }
            SettingsGap()
            SettingsGroup {
                SettingsRow(
                    title = "日夜模式",
                    value = when (mode) {
                        ThemeMode.FOLLOW_SYSTEM -> stringResource(R.string.theme_follow_system)
                        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                        ThemeMode.DARK -> stringResource(R.string.theme_dark)
                    },
                    glyph = SettingsGlyph.DAY_NIGHT,
                    tint = colors.accent,
                    divider = false,
                    onClick = { themeSheet = true },
                )
            }
            SettingsGap()
            SettingsGroup {
                SettingsRow(
                    title = "API 设置",
                    glyph = SettingsGlyph.API,
                    tint = colors.indigo,
                    onClick = onOpenApi,
                )
                SettingsRow(
                    title = "系统设置",
                    glyph = SettingsGlyph.GEAR,
                    tint = colors.gray,
                    divider = false,
                    onClick = soon,
                )
            }
        }

        IosActionSheet(
            visible = themeSheet,
            actions = listOf(
                SheetAction(
                    title = stringResource(R.string.theme_follow_system),
                    selected = mode == ThemeMode.FOLLOW_SYSTEM,
                ) {
                    onModeChange(ThemeMode.FOLLOW_SYSTEM)
                    themeSheet = false
                },
                SheetAction(
                    title = stringResource(R.string.theme_light),
                    selected = mode == ThemeMode.LIGHT,
                ) {
                    onModeChange(ThemeMode.LIGHT)
                    themeSheet = false
                },
                SheetAction(
                    title = stringResource(R.string.theme_dark),
                    selected = mode == ThemeMode.DARK,
                ) {
                    onModeChange(ThemeMode.DARK)
                    themeSheet = false
                },
            ),
            cancelText = stringResource(R.string.cancel),
            onDismiss = { themeSheet = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}

@Composable
private fun AccountCardRow(avatar: String, name: String, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (pressed) colors.fill else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .height(88.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarCircle(source = avatar, name = name, size = 60.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                text = name,
                maxLines = 1,
                style = TextStyle(color = colors.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                text = "岛屿账户、个人主页等",
                maxLines = 1,
                style = TextStyle(color = colors.secondaryLabel, fontSize = 15.sp),
            )
        }
        SettingsChevron()
    }
}
