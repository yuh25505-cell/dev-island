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
import com.island.phone.app.settings.SettingsSwitchRow
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.ApiStore
import com.island.phone.net.ApiErrorKind
import com.island.phone.net.ApiException
import com.island.phone.net.ApiProbe
import com.island.phone.net.ChatClient
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosAlertDialog
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

@Composable
fun ApiKindScreen(
    kindKey: String,
    onBack: () -> Unit,
    onOpenPresets: () -> Unit,
) {
    val kind = ApiKind.fromKey(kindKey) ?: ApiKind.CHAT
    val context = LocalContext.current.applicationContext
    val store = remember { ApiStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberApiPresets(store)
    val bindings by rememberApiBindings(store)
    val binding = bindings[kind]
    val preset = presets.firstOrNull { it.id == binding?.presetId }

    var presetSheet by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var resultOn by remember { mutableStateOf(false) }
    var resultTitle by remember { mutableStateOf("") }
    var resultMessage by remember { mutableStateOf("") }

    val runTest: () -> Unit = {
        scope.launch {
            testing = true
            val config = store.configFor(kind)
            val problem = when {
                config == null -> "还没有选择预设"
                config.baseUrl.isBlank() -> "接口地址还没填"
                config.apiKey.isBlank() -> "密钥还没填"
                kind.chatLike && config.model.isBlank() -> "模型名还没填"
                else -> null
            }
            if (config == null || problem != null) {
                resultTitle = "无法测试"
                resultMessage = problem.orEmpty()
            } else {
                val error = try {
                    if (kind.chatLike) ChatClient().testConnection(config) else ApiProbe.probe(config)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ApiException(ApiErrorKind.NETWORK, null, e.message.orEmpty())
                }
                if (error == null) {
                    resultTitle = "连接成功"
                    resultMessage = if (kind.chatLike) "" else "服务器可以连上，密钥没有被拒绝"
                } else {
                    resultTitle = "连接失败"
                    resultMessage = describeError(error)
                }
            }
            resultOn = true
            testing = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = kind.label, largeTitle = false, backText = "API 设置", onBack = onBack) {
            Spacer(Modifier.height(20.dp))
            val showStream = kind.chatLike && binding != null
            SettingsGroup {
                SettingsRow(
                    title = "预设",
                    value = if (preset != null) shortText(presetTitle(preset), 14) else "未选择",
                    divider = showStream,
                    onClick = { presetSheet = true },
                )
                if (showStream) {
                    SettingsSwitchRow(
                        title = "流式输出",
                        checked = binding?.stream ?: true,
                        divider = false,
                        onChange = { on -> scope.launch { store.setStream(kind, on) } },
                    )
                }
            }
            SettingsGap()
            SettingsGroup {
                SettingsActionRow(
                    title = if (testing) "测试中…" else "测试连接",
                    enabled = preset != null && !testing,
                    onClick = runTest,
                )
            }
        }

        IosActionSheet(
            visible = presetSheet,
            actions = buildList {
                presets.forEach { p ->
                    add(
                        SheetAction(title = presetTitle(p), selected = p.id == binding?.presetId) {
                            presetSheet = false
                            scope.launch { store.bind(kind, p.id) }
                        },
                    )
                }
                add(
                    SheetAction(title = "管理预设池") {
                        presetSheet = false
                        onOpenPresets()
                    },
                )
                if (binding != null) {
                    add(
                        SheetAction(title = "不使用", destructive = true) {
                            presetSheet = false
                            scope.launch { store.unbind(kind) }
                        },
                    )
                }
            },
            cancelText = "取消",
            onDismiss = { presetSheet = false },
        )

        IosAlertDialog(
            visible = resultOn,
            title = resultTitle,
            message = resultMessage,
            okText = "好",
            onDismiss = { resultOn = false },
        )
    }
}

private fun describeError(e: ApiException): String {
    val head = when (e.kind) {
        ApiErrorKind.AUTH -> "密钥不对或没有权限"
        ApiErrorKind.BAD_URL -> "接口地址不对"
        ApiErrorKind.TIMEOUT -> "连接超时"
        ApiErrorKind.NETWORK -> "网络有问题"
        ApiErrorKind.RATE_LIMIT -> "请求太频繁"
        ApiErrorKind.SERVER -> "服务器出错了"
        ApiErrorKind.BAD_REQUEST -> "请求被拒绝，可能是模型名不对"
        ApiErrorKind.PARSE -> "服务返回的内容看不懂"
        ApiErrorKind.EMPTY -> "没有返回内容"
    }
    val detail = e.message.orEmpty().take(120)
    return if (detail.isBlank() || detail == head) head else "$head\n$detail"
}
