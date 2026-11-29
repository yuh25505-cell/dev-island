package com.island.phone.app.settings.system

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.files.RingtoneFiles
import com.island.phone.data.files.RingtoneImport
import com.island.phone.data.settings.Ringtone
import com.island.phone.data.settings.RingtoneStore
import com.island.phone.service.RingtonePlayer
import com.island.phone.ui.dialog.IosAlertDialog
import com.island.phone.ui.dialog.IosTextEditDialog
import com.island.phone.ui.dialog.IosToast
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun RingtoneScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember { RingtoneStore(context) }
    val scope = rememberCoroutineScope()
    val ringtones by store.ringtones.collectAsState(initial = emptyList())
    val selectedId by store.selectedId.collectAsState(initial = "")
    val effectiveId = ringtones.firstOrNull { it.id == selectedId }?.id ?: ""

    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Ringtone?>(null) }
    var editVisible by remember { mutableStateOf(false) }
    var alertOn by remember { mutableStateOf(false) }
    var alertTitle by remember { mutableStateOf("") }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { RingtonePlayer.stop() }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                when (val result = RingtoneFiles.import(context, uri)) {
                    is RingtoneImport.Done -> {
                        store.add(Ringtone(UUID.randomUUID().toString(), result.displayName, result.fileName))
                        toastText = "已导入"
                        toastOn = true
                    }
                    RingtoneImport.TooBig -> {
                        alertTitle = "音频太大，请选 15MB 以内的"
                        alertOn = true
                    }
                    RingtoneImport.NotAudio -> {
                        alertTitle = "这不是可用的音频文件"
                        alertOn = true
                    }
                    RingtoneImport.Failed -> {
                        alertTitle = "导入失败"
                        alertOn = true
                    }
                }
                busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "消息铃声", largeTitle = false, backText = "系统通知", onBack = onBack) {
            Spacer(Modifier.height(20.dp))
            SettingsGroup {
                ToneRow(
                    title = "系统默认",
                    selected = effectiveId.isEmpty(),
                    divider = ringtones.isNotEmpty(),
                    onClick = {
                        scope.launch { store.select("") }
                        RingtonePlayer.previewSystemDefault(context)
                    },
                    onMore = null,
                )
                ringtones.forEachIndexed { index, item ->
                    ToneRow(
                        title = item.name,
                        selected = effectiveId == item.id,
                        divider = index < ringtones.lastIndex,
                        onClick = {
                            scope.launch { store.select(item.id) }
                            RingtonePlayer.preview(context, RingtoneFiles.fileOf(context, item.fileName))
                        },
                        onMore = {
                            editing = item
                            editVisible = true
                        },
                    )
                }
            }
            SettingsGap()
            SettingsGroup {
                SettingsActionRow(title = "导入音频", enabled = !busy) {
                    picker.launch(arrayOf("audio/*"))
                }
            }
        }

        IosTextEditDialog(
            visible = editVisible,
            title = "编辑铃声",
            values = listOf(editing?.name.orEmpty()),
            maxLength = 30,
            cancelText = "取消",
            saveText = "保存",
            resetText = "删除",
            onSave = { list ->
                val target = editing
                val name = list.firstOrNull().orEmpty().trim()
                if (target != null && name.isNotEmpty()) {
                    scope.launch { store.rename(target.id, name) }
                }
                editVisible = false
            },
            onReset = {
                val target = editing
                if (target != null) {
                    RingtonePlayer.stop()
                    scope.launch {
                        store.remove(target.id)
                        RingtoneFiles.delete(context, target.fileName)
                    }
                }
                editVisible = false
            },
            onDismiss = { editVisible = false },
        )

        IosAlertDialog(
            visible = alertOn,
            title = alertTitle,
            message = "",
            okText = "好",
            onDismiss = { alertOn = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}

@Composable
private fun ToneRow(
    title: String,
    selected: Boolean,
    divider: Boolean,
    onClick: () -> Unit,
    onMore: (() -> Unit)?,
) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()

    Box(
        Modifier
            .fillMaxWidth()
            .background(if (pressed) colors.fill else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(start = 16.dp, end = if (onMore != null) 0.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = title,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = colors.label, fontSize = 17.sp),
            )
            if (selected) {
                Canvas(Modifier.size(16.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.08f, size.height * 0.55f)
                        lineTo(size.width * 0.4f, size.height * 0.85f)
                        lineTo(size.width * 0.92f, size.height * 0.15f)
                    }
                    drawPath(
                        path = path,
                        color = colors.accent,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            if (onMore != null) {
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(44.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onMore,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(22.dp)) {
                        val stroke = 1.5.dp.toPx()
                        drawCircle(
                            color = colors.accent,
                            radius = size.minDimension / 2f - stroke / 2f,
                            style = Stroke(width = stroke),
                        )
                        val dot = 1.5.dp.toPx()
                        drawCircle(colors.accent, dot, Offset(size.width * 0.3f, size.height / 2f))
                        drawCircle(colors.accent, dot, Offset(size.width * 0.5f, size.height / 2f))
                        drawCircle(colors.accent, dot, Offset(size.width * 0.7f, size.height / 2f))
                    }
                }
            }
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
