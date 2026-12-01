package com.island.phone.app.settings.prompt

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.ai.prompt.DEFAULT_PRESET_ID
import com.island.phone.ai.prompt.PromptDefaults
import com.island.phone.ai.prompt.PromptGroup
import com.island.phone.ai.prompt.PromptModule
import com.island.phone.ai.prompt.PromptTask
import com.island.phone.ai.prompt.WordLimit
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.PromptStore
import com.island.phone.data.settings.PromptTransfer
import com.island.phone.data.settings.WordCountStore
import com.island.phone.ui.control.IosSegmented
import com.island.phone.ui.dialog.FormField
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosFormDialog
import com.island.phone.ui.dialog.IosMenu
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.MenuGlyph
import com.island.phone.ui.dialog.MenuItem
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

// 一套预设的唯一页面：条目 / 预览同页切换，编辑是弹出的卡片面板，所有操作都在这一层完成
@Composable
fun PromptPresetEditScreen(
    id: String,
    onBack: () -> Unit,
) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val store = remember { PromptStore(context) }
    val wordStore = remember { WordCountStore(context) }
    val scope = rememberCoroutineScope()
    val presets by rememberPromptPresets(store)
    val limits by wordStore.limits.collectAsState(initial = emptyMap<String, WordLimit>())
    val preset = presets.firstOrNull { it.id == id }
    val isDefault = id == DEFAULT_PRESET_ID

    var tab by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    var viewportPx by remember { mutableIntStateOf(0) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var menuOn by remember { mutableStateOf(false) }
    var nameDialog by remember { mutableStateOf(false) }
    var confirmSheet by remember { mutableStateOf(false) }
    var taskSheet by remember { mutableStateOf(false) }
    var task by remember { mutableStateOf(PromptTask.CHAT) }
    var sample by remember { mutableStateOf(true) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }

    val showToast: (String) -> Unit = {
        toastText = it
        toastOn = true
    }

    LaunchedEffect(tab) { scroll.scrollTo(0) }

    val bgScale by animateFloatAsState(if (editingId != null) 0.94f else 1f, tween(300), label = "bg")

    val exportPick = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val p = preset
        if (uri != null && p != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val out = context.contentResolver.openOutputStream(uri) ?: error("cannot open")
                        out.use { it.write(PromptTransfer.export(p).toByteArray(Charsets.UTF_8)) }
                    }.isSuccess
                }
                showToast(if (ok) "已导出" else "导出失败")
            }
        }
    }

    Box(Modifier.fillMaxSize().background(colors.groupedBackground)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = bgScale
                    scaleY = bgScale
                    clip = bgScale < 0.999f
                    shape = RoundedCornerShape(12.dp)
                },
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(colors.groupedBackground)
                    .statusBarsPadding(),
            ) {
                TopBar(
                    title = preset?.displayName.orEmpty(),
                    onBack = onBack,
                    onTitle = { nameDialog = true },
                    onMore = { menuOn = true },
                )
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    IosSegmented(
                        options = listOf("条目", "预览"),
                        selected = tab,
                        onSelect = { tab = it },
                    )
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { viewportPx = it.height }
                        .verticalScroll(scroll)
                        .navigationBarsPadding(),
                ) {
                    if (preset != null) {
                        if (tab == 0) {
                            PromptItemsView(
                                preset = preset,
                                limits = limits,
                                scroll = scroll,
                                viewportPx = viewportPx,
                                onToggle = { m, on ->
                                    scope.launch { store.save(preset.withModule(m.copy(enabled = on))) }
                                },
                                onOpen = { m -> editingId = m.id },
                                onAdd = { g -> addModule(scope, store, preset, g) { editingId = it } },
                                onReorder = { p -> scope.launch { store.save(p) } },
                            )
                        } else {
                            PromptPreviewView(
                                preset = preset,
                                limits = limits,
                                task = task,
                                sample = sample,
                                onOpenTask = { taskSheet = true },
                                onSample = { sample = it },
                            )
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }

        if (preset != null) {
            PromptEditSheet(
                preset = preset,
                moduleId = editingId,
                onSave = { p -> scope.launch { store.save(p) } },
                onClose = { editingId = null },
            )
        }

        IosMenu(
            visible = menuOn,
            items = listOf(
                MenuItem("重命名", MenuGlyph.PEN) { nameDialog = true },
                MenuItem("复制", MenuGlyph.COPY) {
                    if (preset != null) {
                        scope.launch {
                            store.save(
                                preset.copy(
                                    id = UUID.randomUUID().toString(),
                                    name = preset.displayName + " 副本",
                                ),
                            )
                            showToast("已复制")
                        }
                    }
                },
                MenuItem("导出", MenuGlyph.SHARE) {
                    if (preset != null) {
                        val safe = preset.displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                        exportPick.launch("island-prompt-$safe.json")
                    }
                },
                MenuItem(
                    title = if (isDefault) "恢复默认" else "删除",
                    glyph = if (isDefault) MenuGlyph.RESET else MenuGlyph.TRASH,
                    destructive = true,
                ) { confirmSheet = true },
            ),
            onDismiss = { menuOn = false },
        )

        IosActionSheet(
            visible = confirmSheet,
            actions = listOf(
                SheetAction(title = if (isDefault) "恢复默认" else "删除预设", destructive = true) {
                    confirmSheet = false
                    scope.launch {
                        // 先真正删掉，再退回列表；先退回的话这个页面一消失，删除动作就跟着被取消了
                        if (isDefault) {
                            store.save(PromptDefaults.preset())
                        } else {
                            store.delete(id)
                            onBack()
                        }
                    }
                },
            ),
            cancelText = "取消",
            onDismiss = { confirmSheet = false },
        )

        IosActionSheet(
            visible = taskSheet,
            actions = PromptTask.values().map { t ->
                SheetAction(title = t.label, selected = t == task) {
                    task = t
                    taskSheet = false
                }
            },
            cancelText = "取消",
            onDismiss = { taskSheet = false },
        )

        IosFormDialog(
            visible = nameDialog,
            title = "名称",
            fields = listOf(FormField(label = "名称", maxLength = 30)),
            values = listOf(preset?.name.orEmpty()),
            saveText = "保存",
            cancelText = "取消",
            onSave = { v ->
                val text = v.firstOrNull().orEmpty().trim()
                if (preset != null) scope.launch { store.save(preset.copy(name = text)) }
                nameDialog = false
            },
            onDismiss = { nameDialog = false },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}

// 新增一条自己的条目，放在那一组的最后，马上打开编辑面板
private fun addModule(
    scope: kotlinx.coroutines.CoroutineScope,
    store: PromptStore,
    preset: com.island.phone.ai.prompt.PromptPreset,
    group: PromptGroup,
    onCreated: (String) -> Unit,
) {
    val m = PromptModule(
        id = UUID.randomUUID().toString(),
        slot = null,
        group = group,
        title = "新条目",
        enabled = true,
        text = "",
    )
    scope.launch {
        store.save(preset.copy(modules = preset.modules + m))
        onCreated(m.id)
    }
}

@Composable
private fun TopBar(
    title: String,
    onBack: () -> Unit,
    onTitle: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = IslandTheme.colors
    Box(Modifier.fillMaxWidth().height(44.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 96.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTitle,
                    )
                    .padding(vertical = 10.dp),
                style = TextStyle(color = colors.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            )
        }
        BackButton(onBack, Modifier.align(Alignment.CenterStart))
        MoreButton(onMore, Modifier.align(Alignment.CenterEnd))
    }
}

@Composable
private fun BackButton(onClick: () -> Unit, modifier: Modifier) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier
            .height(44.dp)
            .graphicsLayer { alpha = if (pressed) 0.4f else 1f }
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 12.dp, height = 20.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.9f, size.height * 0.05f)
                lineTo(size.width * 0.1f, size.height * 0.5f)
                lineTo(size.width * 0.9f, size.height * 0.95f)
            }
            drawPath(
                path = path,
                color = colors.accent,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        Spacer(Modifier.width(6.dp))
        BasicText(text = "预设", style = TextStyle(color = colors.accent, fontSize = 17.sp))
    }
}

@Composable
private fun MoreButton(onClick: () -> Unit, modifier: Modifier) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .size(44.dp)
            .graphicsLayer { alpha = if (pressed) 0.4f else 1f }
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(26.dp)) {
            drawCircle(color = colors.accent, style = Stroke(width = 1.6.dp.toPx()))
            val cy = size.height / 2f
            val r = 1.6.dp.toPx()
            drawCircle(colors.accent, r, Offset(size.width * 0.3f, cy))
            drawCircle(colors.accent, r, Offset(size.width * 0.5f, cy))
            drawCircle(colors.accent, r, Offset(size.width * 0.7f, cy))
        }
        Spacer(Modifier.width(0.dp))
    }
}
