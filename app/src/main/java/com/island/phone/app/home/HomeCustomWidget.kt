package com.island.phone.app.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.island.phone.app.home.widget.custom.CustomWidgetView
import com.island.phone.app.home.widget.custom.CwInstance
import com.island.phone.app.home.widget.custom.CwInstances
import com.island.phone.app.home.widget.custom.CwLibrary
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.files.HomeWidgetImages
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosMediaEditDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.launch

// 点一下桌面上的自定义组件，就把它的编号放在这里，下面的控制器看到后直接弹出填内容和换图片的窗口
internal object CustomWidgetTap {
    val request = mutableStateOf<Int?>(null)
}

// 桌面上的自定义组件：从组件库取内容，用这个组件自己填的内容和图片，脚本的存档也跟着这个组件走
@Composable
internal fun HomeCustomWidgetBody(item: HomeWidgetItem, editing: Boolean) {
    val colors = IslandTheme.colors
    val dark = colors.background.luminance() < 0.5f
    val context = LocalContext.current.applicationContext
    remember {
        CwLibrary.init(context)
        CwInstances.init(context)
        0
    }
    val ver = CwInstances.version.value
    val n = item.copy
    val inst = CwInstances.get(n)
    val def = if (inst == null) null else CwLibrary.find(inst.defId)
    if (inst == null || def == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BasicText(
                text = "组件已被删除",
                style = TextStyle(color = colors.label.copy(alpha = 0.4f), fontSize = 14.sp),
            )
        }
        return
    }
    val fields = def.fieldDefaults() + inst.fields
    val images = inst.images.filterValues { it.isNotBlank() }
    val tapSource = remember { MutableInteractionSource() }
    // 组件里脚本自己要响应点击的地方，点击归脚本；其余地方点一下就打开编辑窗口
    CustomWidgetView(
        html = def.fullHtml(),
        css = def.css,
        images = images,
        fields = fields,
        stateJson = inst.state,
        dark = dark,
        textColor = colors.label,
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = tapSource, indication = null, enabled = !editing) {
                CustomWidgetTap.request.value = n
            },
        interactive = !editing,
        reloadKey = ver,
        onSave = { json -> CwInstances.setState(n, json) },
    )
}

// 点桌面编辑模式下自定义组件右上角的按钮：填内容、换图片、改尺寸、改代码、清存档
@Composable
internal fun HomeCustomWidgetController(
    trigger: HomeWidgetItem?,
    layout: HomeLayoutState,
    onConsumed: () -> Unit,
    onLayoutChanged: () -> Unit,
    onBusy: (Boolean) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var itemId by remember { mutableStateOf("") }
    var copyN by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(0) }
    var pendCols by remember { mutableIntStateOf(2) }
    var mediaOpen by remember { mutableStateOf(false) }
    var editorId by remember { mutableStateOf<String?>(null) }
    var toastVisible by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }

    LaunchedEffect(trigger) {
        if (trigger != null) {
            itemId = trigger.id
            copyN = trigger.copy
            step = 1
            onConsumed()
        }
    }

    // 平时直接点一下组件：有可填的内容或图片就直接弹出编辑窗口，没有就不打扰
    val tapped = CustomWidgetTap.request.value
    LaunchedEffect(tapped) {
        if (tapped != null) {
            CustomWidgetTap.request.value = null
            val tappedInst = CwInstances.get(tapped)
            val tappedDef = if (tappedInst == null) null else CwLibrary.find(tappedInst.defId)
            if (tappedDef != null && (tappedDef.images.isNotEmpty() || tappedDef.fields.isNotEmpty())) {
                copyN = tapped
                mediaOpen = true
            }
        }
    }

    LaunchedEffect(editorId, mediaOpen) {
        onBusy(editorId != null || mediaOpen)
    }

    val showToast: (String) -> Unit = { text ->
        toastText = text
        toastVisible = true
    }

    @Suppress("UNUSED_VARIABLE")
    val ver = CwInstances.version.value
    val inst = CwInstances.get(copyN)
    val def = if (inst == null) null else CwLibrary.find(inst.defId)
    val imgKeys = def?.images?.map { it.key } ?: emptyList()
    val fieldDefs = def?.fields ?: emptyList()
    val curCols = inst?.cols ?: 0

    IosActionSheet(
        visible = step == 1,
        actions = listOf(
            SheetAction(title = "组件内容") {
                step = 0
                if (imgKeys.isEmpty() && fieldDefs.isEmpty()) {
                    showToast("这个组件没有可填的内容")
                } else {
                    mediaOpen = true
                }
            },
            SheetAction(title = "更改尺寸") { step = 2 },
            SheetAction(title = "编辑组件") {
                step = 0
                editorId = def?.id
            },
            SheetAction(title = "清除存档", destructive = true) { step = 4 },
        ),
        cancelText = "取消",
        onDismiss = { step = 0 },
    )

    IosActionSheet(
        visible = step == 2,
        actions = (1..HOME_COLUMNS).map { n ->
            SheetAction(title = "宽 $n 格", selected = curCols == n) {
                pendCols = n
                step = 3
            }
        },
        cancelText = "取消",
        onDismiss = { step = 0 },
    )

    IosActionSheet(
        visible = step == 3,
        actions = (1..HOME_ROWS).map { n ->
            SheetAction(title = "高 $n 格", selected = (inst?.rows ?: 0) == n) {
                step = 0
                if (layout.resizeCustom(itemId, pendCols, n)) {
                    onLayoutChanged()
                } else {
                    showToast("放不下了")
                }
            }
        },
        cancelText = "取消",
        onDismiss = { step = 0 },
    )

    IosActionSheet(
        visible = step == 4,
        actions = listOf(
            SheetAction(title = "清除存档", destructive = true) {
                step = 0
                val cur = CwInstances.get(copyN)
                if (cur != null) {
                    CwInstances.update(CwInstance(cur.n, cur.defId, cur.cols, cur.rows, cur.fields, cur.images, ""))
                    showToast("已清除")
                }
            },
        ),
        cancelText = "取消",
        onDismiss = { step = 0 },
    )

    IosMediaEditDialog(
        visible = mediaOpen && inst != null && def != null,
        title = def?.name ?: "",
        images = imgKeys.map { k -> inst?.images?.get(k) ?: "" },
        texts = fieldDefs.map { f -> inst?.fields?.get(f.key) ?: f.initial },
        textLabels = fieldDefs.map { f -> f.label },
        maxLength = 500,
        linkHint = "图片链接",
        localHint = "相册图片",
        pickText = "相册",
        cancelText = "取消",
        saveText = "保存",
        resetText = "恢复默认",
        onImport = { uri -> HomeWidgetImages.importPicked(context, uri) },
        onSave = { imgs, txts ->
            val n = copyN
            val keys = imgKeys
            val defs = fieldDefs
            scope.launch {
                val cur = CwInstances.get(n) ?: return@launch
                val saved = HomeWidgetImages.commit(context, imgs, cur.images.values.toList())
                val im = LinkedHashMap<String, String>()
                keys.forEachIndexed { i, k -> im[k] = saved.getOrElse(i) { "" } }
                val fm = LinkedHashMap<String, String>()
                defs.forEachIndexed { i, f ->
                    val v = txts.getOrElse(i) { f.initial }
                    if (v != f.initial) fm[f.key] = v
                }
                CwInstances.update(CwInstance(cur.n, cur.defId, cur.cols, cur.rows, fm, im, cur.state))
            }
            mediaOpen = false
        },
        onReset = {
            val n = copyN
            scope.launch {
                val cur = CwInstances.get(n) ?: return@launch
                HomeWidgetImages.commit(context, emptyList(), cur.images.values.toList())
                CwInstances.update(CwInstance(cur.n, cur.defId, cur.cols, cur.rows, emptyMap(), emptyMap(), cur.state))
            }
            mediaOpen = false
        },
        onDismiss = { mediaOpen = false },
    )

    val ed = editorId
    if (ed != null) {
        HomeWidgetEditor(defId = ed, onBack = { editorId = null })
    }

    IosToast(
        visible = toastVisible,
        text = toastText,
        onDismiss = { toastVisible = false },
    )
}
