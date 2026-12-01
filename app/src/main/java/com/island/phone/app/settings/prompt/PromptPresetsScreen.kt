package com.island.phone.app.settings.prompt

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.ai.prompt.DEFAULT_PRESET_ID
import com.island.phone.ai.prompt.PromptDefaults
import com.island.phone.ai.prompt.PromptStats
import com.island.phone.ai.prompt.WordLimit
import com.island.phone.app.settings.SettingsChevron
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.api.shortText
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.PromptStore
import com.island.phone.data.settings.PromptTransfer
import com.island.phone.data.settings.WordCountStore
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosAlertDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

// 预设 App 的首页，从主屏幕的「预设」图标进入
// 顶部是新建、导入；每套预设一张卡片，显示名称、用途、占用字数
@Composable
fun PromptPresetsScreen(
    onOpenEdit: (String) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val store = remember { PromptStore(context) }
    val wordStore = remember { WordCountStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberPromptPresets(store)
    val selection by rememberPromptSelection(store)
    val limits by wordStore.limits.collectAsState(initial = emptyMap<String, WordLimit>())
    val kinds = remember { ApiKind.values().filter { it.chatLike } }

    var pickKind by remember { mutableStateOf<ApiKind?>(null) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    var alertOn by remember { mutableStateOf(false) }

    val importPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val count = withContext(Dispatchers.IO) {
                    runCatching {
                        val input = context.contentResolver.openInputStream(uri) ?: error("cannot open")
                        val raw = input.use { String(it.readBytes(), Charsets.UTF_8) }
                        val list = PromptTransfer.parse(raw)
                        if (list == null) -1 else store.importPresets(list)
                    }.getOrDefault(-1)
                }
                if (count < 0) {
                    alertOn = true
                } else {
                    toastText = "已导入 $count 个预设"
                    toastOn = true
                }
            }
        }
    }

    val currentId = pickKind?.let { selection[it] } ?: DEFAULT_PRESET_ID

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "预设", largeTitle = true) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TopButton(text = "新建", modifier = Modifier.weight(1f)) {
                    val id = UUID.randomUUID().toString()
                    scope.launch {
                        store.save(PromptDefaults.fresh(id, "新预设"))
                        onOpenEdit(id)
                    }
                }
                TopButton(text = "导入", modifier = Modifier.weight(1f)) {
                    importPick.launch(arrayOf("*/*"))
                }
            }
            SettingsGap()
            SettingsGroup {
                presets.forEachIndexed { index, p ->
                    PresetCard(
                        name = p.displayName,
                        purpose = PromptStats.purpose(p),
                        chars = PromptStats.totalChars(p, limits),
                        divider = index < presets.lastIndex,
                    ) { onOpenEdit(p.id) }
                }
            }
            SettingsGap()
            SettingsGroup {
                kinds.forEachIndexed { index, kind ->
                    val chosen = presets.firstOrNull { it.id == selection[kind] }
                        ?: presets.firstOrNull { it.id == DEFAULT_PRESET_ID }
                    SettingsRow(
                        title = kind.label,
                        value = shortText(chosen?.displayName.orEmpty(), 10),
                        divider = index < kinds.lastIndex,
                    ) { pickKind = kind }
                }
            }
        }

        IosActionSheet(
            visible = pickKind != null,
            actions = presets.map { p ->
                SheetAction(title = p.displayName, selected = p.id == currentId) {
                    val kind = pickKind
                    pickKind = null
                    if (kind != null) scope.launch { store.select(kind, p.id) }
                }
            },
            cancelText = "取消",
            onDismiss = { pickKind = null },
        )

        IosAlertDialog(
            visible = alertOn,
            title = "导入失败",
            message = "这不是岛屿机的预设文件",
            okText = "好",
            onDismiss = { alertOn = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}

@Composable
private fun TopButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) colors.fill else colors.groupedCard)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = text, style = TextStyle(color = colors.accent, fontSize = 17.sp))
    }
}

@Composable
private fun PresetCard(
    name: String,
    purpose: String,
    chars: Int,
    divider: Boolean,
    onClick: () -> Unit,
) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier
            .fillMaxWidth()
            .background(if (pressed) colors.fill else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = colors.label, fontSize = 17.sp),
                )
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = "$purpose · ${chars}字",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = colors.secondaryLabel, fontSize = 14.sp),
                )
            }
            Spacer(Modifier.width(8.dp))
            SettingsChevron()
        }
        if (divider) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(colors.separator),
            )
        }
    }
}
