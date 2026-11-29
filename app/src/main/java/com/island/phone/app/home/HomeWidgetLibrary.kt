package com.island.phone.app.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.app.home.widget.custom.CustomWidgetView
import com.island.phone.app.home.widget.custom.CwCodec
import com.island.phone.app.home.widget.custom.CwDef
import com.island.phone.app.home.widget.custom.CwLibrary
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.files.HomeWidgetStyleTransfer
import com.island.phone.data.settings.HomeWidgetTextStore
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosAlertDialog
import com.island.phone.ui.dialog.IosTextEditDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.launch

private val LibSizes = listOf(1 to 1, 2 to 1, 2 to 2, 4 to 1, 4 to 2, 2 to 3, 4 to 3, 2 to 4, 4 to 4)

// 组件库：看所有组件的真实预览、新建、导入、导出、编辑、添加到桌面
@Composable
internal fun HomeWidgetLibrary(
    visible: Boolean,
    store: HomeWidgetTextStore,
    onAddBuiltin: (HomeWidgetKind) -> Unit,
    onAddCustom: (String, Int, Int) -> Boolean,
    onDismiss: () -> Unit,
) {
    if (visible) LibraryBody(store, onAddBuiltin, onAddCustom, onDismiss)
}

@Composable
private fun LibraryBody(
    store: HomeWidgetTextStore,
    onAddBuiltin: (HomeWidgetKind) -> Unit,
    onAddCustom: (String, Int, Int) -> Boolean,
    onDismiss: () -> Unit,
) {
    val colors = IslandTheme.colors
    val dark = colors.background.luminance() < 0.5f
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    remember {
        CwLibrary.init(context)
        0
    }
    val defs = CwLibrary.defs
    var picking by remember { mutableStateOf(false) }
    var nameMode by remember { mutableStateOf(0) }
    var nameInit by remember { mutableStateOf("") }
    var pendCols by remember { mutableStateOf(2) }
    var pendRows by remember { mutableStateOf(2) }
    var menuId by remember { mutableStateOf<String?>(null) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var guideOpen by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf(0) }
    var alertVisible by remember { mutableStateOf(false) }
    var alertTitle by remember { mutableStateOf("") }
    var alertMessage by remember { mutableStateOf("") }
    var toastVisible by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }

    val showToast: (String) -> Unit = { text ->
        toastText = text
        toastVisible = true
    }
    val showAlert: (String, String) -> Unit = { title, message ->
        alertTitle = title
        alertMessage = message
        alertVisible = true
    }
    val takeImported: (String?) -> Unit = { raw ->
        if (raw.isNullOrBlank()) {
            showAlert("导入失败", "没有读到内容")
        } else {
            val r = CwCodec.decodePack(raw)
            val d = r.def
            if (d == null) {
                showAlert("导入失败", r.error ?: "内容不对")
            } else {
                CwLibrary.add(d, 0)
                showToast("已导入")
            }
        }
    }
    val current: CwDef? = menuId?.let { id -> defs.firstOrNull { it.id == id } }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch { takeImported(HomeWidgetStyleTransfer.read(context, uri)) }
        }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val d = current
        if (uri != null && d != null) {
            scope.launch {
                if (HomeWidgetStyleTransfer.write(context, uri, CwCodec.encodePack(d))) {
                    showToast("已保存")
                } else {
                    showAlert("保存失败", "文件没有写进去")
                }
            }
        }
    }

    BackHandler(enabled = true) {
        if (picking) picking = false else onDismiss()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(44.dp)) {
                BasicText(
                    text = if (picking) "选择尺寸" else "组件库",
                    modifier = Modifier.align(Alignment.Center),
                    style = TextStyle(color = colors.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                )
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibTextButton("返回") { if (picking) picking = false else onDismiss() }
                    if (!picking) {
                        Row {
                            LibTextButton("导入") { step = 4 }
                            LibTextButton("新建") { picking = true }
                        }
                    }
                }
            }

            if (picking) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    LibSizes.chunked(3).forEach { rowItems ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                            rowItems.forEach { size ->
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                            pendCols = size.first
                                            pendRows = size.second
                                            nameInit = ""
                                            nameMode = 1
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(Modifier.height(72.dp), contentAlignment = Alignment.Center) {
                                        Box(
                                            Modifier
                                                .size(width = (size.first * 16).dp, height = (size.second * 16).dp)
                                                .background(colors.fill, RoundedCornerShape(8.dp)),
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    BasicText(
                                        text = "${size.first}×${size.second}",
                                        style = TextStyle(color = colors.label, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                                    )
                                }
                            }
                            repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            } else {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val cellW = (maxWidth - 32.dp) / HOME_COLUMNS
                    LazyColumn(Modifier.fillMaxSize()) {
                        item { LibGuideRow { guideOpen = true } }
                        item { LibSection("内置组件") }
                        items(HomeWidgetKind.values().filter { it != HomeWidgetKind.CUSTOM }, key = { "b_" + it.name }) { kind ->
                            val item = HomeCatalog.items[HomeCatalog.widgetBaseId(kind)] as? HomeWidgetItem
                            if (item != null) {
                                LibCard(
                                    title = item.label,
                                    actionText = "添加",
                                    onAction = { onAddBuiltin(kind) },
                                ) {
                                    Box(Modifier.size(width = cellW * item.columnSpan, height = cellW * item.rowSpan)) {
                                        HomeWidgetBody(item = item, store = store, editing = true, onEdit = { })
                                    }
                                }
                            }
                        }
                        item { LibSection("我的组件") }
                        if (defs.isEmpty()) {
                            item {
                                BasicText(
                                    text = "还没有组件",
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    style = TextStyle(color = colors.label.copy(alpha = 0.4f), fontSize = 15.sp),
                                )
                            }
                        }
                        items(defs.toList(), key = { it.id }) { d ->
                            LibCard(
                                title = d.name,
                                actionText = "添加",
                                onAction = {
                                    if (!onAddCustom(d.id, d.cols, d.rows)) showToast("放不下了")
                                },
                                secondText = "更多",
                                onSecond = {
                                    menuId = d.id
                                    step = 1
                                },
                            ) {
                                Box(
                                    Modifier
                                        .size(width = cellW * d.cols, height = cellW * d.rows)
                                        .background(colors.fill, RoundedCornerShape(14.dp)),
                                ) {
                                    CustomWidgetView(
                                        html = d.fullHtml(),
                                        css = d.css,
                                        images = emptyMap(),
                                        fields = d.fieldDefaults(),
                                        stateJson = "",
                                        dark = dark,
                                        textColor = colors.label,
                                        modifier = Modifier.fillMaxSize(),
                                        interactive = false,
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
            }
        }

        IosActionSheet(
            visible = step == 1,
            actions = listOf(
                SheetAction(title = "编辑组件") {
                    step = 0
                    editingId = current?.id
                },
                SheetAction(title = "重命名") {
                    step = 0
                    nameInit = current?.name ?: ""
                    nameMode = 2
                },
                SheetAction(title = "复制组件") {
                    step = 0
                    val d = current
                    if (d != null) {
                        val at = defs.indexOfFirst { it.id == d.id }
                        CwLibrary.add(d.copy(id = CwCodec.newId(), name = d.name + " 副本"), at + 1)
                        showToast("已复制")
                    }
                },
                SheetAction(title = "导出组件") { step = 2 },
                SheetAction(title = "删除组件", destructive = true) { step = 3 },
            ),
            cancelText = "取消",
            onDismiss = { step = 0 },
        )

        IosActionSheet(
            visible = step == 2,
            actions = listOf(
                SheetAction(title = "保存为文件") {
                    step = 0
                    val d = current
                    if (d != null) exportPicker.launch(CwCodec.fileName(d.name))
                },
                SheetAction(title = "复制到剪贴板") {
                    step = 0
                    val d = current
                    if (d != null) {
                        if (HomeWidgetStyleTransfer.copyText(context, CwCodec.encodePack(d))) {
                            showToast("已复制")
                        } else {
                            showAlert("复制失败", "没有复制成功")
                        }
                    }
                },
            ),
            cancelText = "取消",
            onDismiss = { step = 0 },
        )

        IosActionSheet(
            visible = step == 3,
            actions = listOf(
                SheetAction(title = "删除组件", destructive = true) {
                    step = 0
                    val d = current
                    if (d != null) {
                        CwLibrary.remove(d.id)
                        showToast("已删除")
                    }
                },
            ),
            cancelText = "取消",
            onDismiss = { step = 0 },
        )

        IosActionSheet(
            visible = step == 4,
            actions = listOf(
                SheetAction(title = "从文件导入") {
                    step = 0
                    importPicker.launch(arrayOf("*/*"))
                },
                SheetAction(title = "从剪贴板导入") {
                    step = 0
                    takeImported(HomeWidgetStyleTransfer.pasteText(context))
                },
            ),
            cancelText = "取消",
            onDismiss = { step = 0 },
        )

        IosTextEditDialog(
            visible = nameMode != 0,
            title = "组件名称",
            values = listOf(nameInit),
            maxLength = 1000,
            cancelText = "取消",
            saveText = "保存",
            resetText = "清空",
            onSave = { lines ->
                val name = (lines.firstOrNull() ?: "").trim()
                if (nameMode == 1) {
                    val d = CwCodec.newDef(name, pendCols, pendRows)
                    CwLibrary.add(d, 0)
                    picking = false
                    editingId = d.id
                } else {
                    val d = current
                    if (d != null) CwLibrary.replace(d.copy(name = name.ifBlank { CwCodec.DefaultName }))
                }
                nameMode = 0
            },
            onReset = { nameInit = "" },
            onDismiss = { nameMode = 0 },
        )

        IosAlertDialog(
            visible = alertVisible,
            title = alertTitle,
            message = alertMessage,
            okText = "好",
            onDismiss = { alertVisible = false },
        )

        IosToast(
            visible = toastVisible,
            text = toastText,
            onDismiss = { toastVisible = false },
        )

        val ed = editingId
        if (ed != null) {
            HomeWidgetEditor(defId = ed, onBack = { editingId = null })
        }

        if (guideOpen) {
            HomeWidgetGuide(onBack = { guideOpen = false })
        }
    }
}

@Composable
private fun LibTextButton(text: String, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    Box(
        Modifier
            .height(44.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = TextStyle(color = colors.accent, fontSize = 16.sp))
    }
}

@Composable
private fun LibGuideRow(onClick: () -> Unit) {
    val colors = IslandTheme.colors
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.secondaryBackground)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .height(48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "自定义组件教程",
            modifier = Modifier.weight(1f),
            style = TextStyle(color = colors.label, fontSize = 16.sp),
        )
        BasicText(
            text = "›",
            style = TextStyle(color = colors.secondaryLabel, fontSize = 20.sp),
        )
    }
}

@Composable
private fun LibSection(text: String) {
    val colors = IslandTheme.colors
    BasicText(
        text = text,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
        style = TextStyle(color = colors.label.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
private fun LibPill(text: String, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    Box(
        Modifier
            .height(30.dp)
            .background(colors.fill, RoundedCornerShape(50))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun LibCard(
    title: String,
    actionText: String,
    onAction: () -> Unit,
    secondText: String? = null,
    onSecond: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val colors = IslandTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = colors.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            )
            if (secondText != null) {
                LibPill(secondText, onSecond)
                Spacer(Modifier.size(8.dp))
            }
            LibPill(actionText, onAction)
        }
        content()
    }
}
