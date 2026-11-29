package com.island.phone.app.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.files.HomeWidgetImages
import com.island.phone.data.settings.SettingsStore
import com.island.phone.ui.dialog.FormField
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosFormDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.security.MessageDigest

@Composable
fun AccountScreen(onBack: () -> Unit) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()
    val name by store.userName.collectAsState(initial = remember { runBlocking { store.userName.first() } })
    val avatar by store.userAvatar.collectAsState(initial = remember { runBlocking { store.userAvatar.first() } })
    val email by store.userEmail.collectAsState(initial = remember { runBlocking { store.userEmail.first() } })
    val pwdTime by store.passwordRequestTime.collectAsState(
        initial = remember { runBlocking { store.passwordRequestTime.first() } },
    )

    var avatarSheet by remember { mutableStateOf(false) }
    var nameDialog by remember { mutableStateOf(false) }
    var pwdDialog by remember { mutableStateOf(false) }
    var pwdSheet by remember { mutableStateOf(false) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    val show: (String) -> Unit = {
        toastText = it
        toastOn = true
    }
    val shownName = settingsDisplayName(name)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = HomeWidgetImages.importPicked(context, uri)
                if (path == null) {
                    show("图片读取失败")
                } else {
                    val saved = HomeWidgetImages.commit(context, listOf(path), listOf(avatar))
                    store.setUserAvatar(saved.firstOrNull().orEmpty())
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "个人账户", largeTitle = false, backText = "设置", onBack = onBack) {
            Spacer(Modifier.height(20.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AvatarCircle(
                    source = avatar,
                    name = shownName,
                    size = 104.dp,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { avatarSheet = true },
                )
                Spacer(Modifier.height(12.dp))
                BasicText(
                    text = shownName,
                    maxLines = 1,
                    style = TextStyle(color = colors.label, fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                )
            }
            Spacer(Modifier.height(28.dp))
            SettingsGroup {
                SettingsRow(
                    title = "名字",
                    value = shownName,
                    onClick = { nameDialog = true },
                )
                SettingsRow(
                    title = "头像",
                    onClick = { avatarSheet = true },
                )
                SettingsValueRow(
                    title = "QQ邮箱",
                    value = email.ifBlank { "未绑定" },
                )
                SettingsRow(
                    title = "修改密码",
                    value = if (pwdTime > 0L) "审核中" else "",
                    divider = false,
                    onClick = { if (pwdTime > 0L) pwdSheet = true else pwdDialog = true },
                )
            }
        }

        IosActionSheet(
            visible = avatarSheet,
            actions = buildList {
                add(
                    SheetAction(title = "从相册选择") {
                        avatarSheet = false
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
                if (avatar.isNotBlank()) {
                    add(
                        SheetAction(title = "移除头像", destructive = true) {
                            avatarSheet = false
                            scope.launch {
                                HomeWidgetImages.commit(context, emptyList(), listOf(avatar))
                                store.setUserAvatar("")
                            }
                        },
                    )
                }
            },
            cancelText = "取消",
            onDismiss = { avatarSheet = false },
        )

        IosActionSheet(
            visible = pwdSheet,
            actions = listOf(
                SheetAction(title = "撤回申请", destructive = true) {
                    pwdSheet = false
                    scope.launch { store.cancelPasswordRequest() }
                },
            ),
            cancelText = "取消",
            onDismiss = { pwdSheet = false },
        )

        IosFormDialog(
            visible = nameDialog,
            title = "名字",
            fields = listOf(FormField(label = "名字", maxLength = 16)),
            values = listOf(name),
            saveText = "保存",
            cancelText = "取消",
            onSave = { v ->
                scope.launch { store.setUserName(v.firstOrNull().orEmpty()) }
                nameDialog = false
            },
            onDismiss = { nameDialog = false },
        )

        IosFormDialog(
            visible = pwdDialog,
            title = "修改密码",
            fields = listOf(
                FormField(label = "新密码", secret = true, maxLength = 6),
                FormField(label = "确认密码", secret = true, maxLength = 6),
            ),
            values = listOf("", ""),
            saveText = "提交申请",
            cancelText = "取消",
            onSave = { v ->
                val first = v.getOrElse(0) { "" }
                val second = v.getOrElse(1) { "" }
                when {
                    first.length != 6 -> show("密码需要 6 位")
                    first != second -> show("两次输入不一致")
                    else -> {
                        scope.launch { store.submitPasswordRequest(sha256(first)) }
                        pwdDialog = false
                        show("申请已提交")
                    }
                }
            },
            onDismiss = { pwdDialog = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}

private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
