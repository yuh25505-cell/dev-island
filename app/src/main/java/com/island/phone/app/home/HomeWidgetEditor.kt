package com.island.phone.app.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.island.phone.app.home.widget.custom.CwFieldDef
import com.island.phone.app.home.widget.custom.CwImageDef
import com.island.phone.app.home.widget.custom.CwLibrary
import com.island.phone.core.theme.IslandTheme
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosCodeEditDialog
import com.island.phone.ui.dialog.IosTextEditDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction

private val KeyPattern = Regex("[A-Za-z0-9_\\-]+")

// 组件编辑页：看预览、改名字和尺寸、写网页结构/样式/脚本、管用户可填的内容和可换的图片
@Composable
internal fun HomeWidgetEditor(defId: String, onBack: () -> Unit) {
    val colors = IslandTheme.colors
    val dark = colors.background.luminance() < 0.5f
    val context = LocalContext.current.applicationContext
    remember {
        CwLibrary.init(context)
        0
    }
    var reload by remember { mutableIntStateOf(0) }
    var errors by remember { mutableStateOf(listOf<String>()) }
    var step by remember { mutableIntStateOf(0) }
    var pendCols by remember { mutableIntStateOf(2) }
    var codeKind by remember { mutableIntStateOf(0) }
    var nameOpen by remember { mutableStateOf(false) }
    var selKind by remember { mutableIntStateOf(0) }
    var selIndex by remember { mutableIntStateOf(-1) }
    var kvOpen by remember { mutableStateOf(false) }
    var kvStage by remember { mutableIntStateOf(0) }
    var kvNonce by remember { mutableIntStateOf(0) }
    var kvKey by remember { mutableStateOf("") }
    var kvLabel by remember { mutableStateOf("") }
    var kvInit by remember { mutableStateOf("") }
    var toastVisible by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }

    BackHandler(enabled = true) { onBack() }

    val def = CwLibrary.find(defId)
    if (def == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val showToast: (String) -> Unit = { text ->
        toastText = text
        toastVisible = true
    }

    val startKv: (Int, Int) -> Unit = { kind, index ->
        val d = CwLibrary.find(defId)
        selKind = kind
        selIndex = index
        kvStage = 0
        kvKey = ""
        kvLabel = ""
        kvInit = ""
        if (d != null) {
            if (kind == 0 && index in d.fields.indices) {
                val f = d.fields[index]
                kvKey = f.key
                kvLabel = f.label
                kvInit = f.initial
            } else if (kind == 1 && index in d.images.indices) {
                val f = d.images[index]
                kvKey = f.key
                kvLabel = f.label
            }
        }
        kvNonce += 1
        kvOpen = true
    }

    val finishKv: (String, String, String) -> Unit = { key, label, initial ->
        val d = CwLibrary.find(defId)
        if (d != null) {
            if (selKind == 0) {
                val list = d.fields.toMutableList()
                val nf = CwFieldDef(key, label, initial)
                if (selIndex in list.indices) list[selIndex] = nf else list.add(nf)
                CwLibrary.replace(d.copy(fields = list))
            } else {
                val list = d.images.toMutableList()
                val nf = CwImageDef(key, label)
                if (selIndex in list.indices) list[selIndex] = nf else list.add(nf)
                CwLibrary.replace(d.copy(images = list))
            }
        }
        kvOpen = false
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
                    text = def.name,
                    modifier = Modifier.align(Alignment.Center).widthIn(max = 200.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = colors.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                )
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EdTextButton("返回") { onBack() }
                    EdTextButton("重新运行") { reload += 1 }
                }
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    val cellW = maxWidth / HOME_COLUMNS
                    Box(
                        Modifier
                            .size(width = cellW * def.cols, height = cellW * def.rows)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.fill),
                    ) {
                        CustomWidgetView(
                            html = def.fullHtml(),
                            css = def.css,
                            images = emptyMap(),
                            fields = def.fieldDefaults(),
                            stateJson = "",
                            dark = dark,
                            textColor = colors.label,
                            modifier = Modifier.fillMaxSize(),
                            interactive = true,
                            reloadKey = reload,
                            onToast = { msg -> showToast(msg) },
                            onErrors = { list -> errors = list },
                        )
                    }
                }

                if (errors.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        errors.take(4).forEach { line ->
                            BasicText(
                                text = line,
                                modifier = Modifier.padding(vertical = 2.dp),
                                style = TextStyle(color = colors.red, fontSize = 13.sp),
                            )
                        }
                    }
                }

                EdSection("基本")
                EdGroup {
                    EdRow("名称", def.name) { nameOpen = true }
                    EdDivider()
                    EdRow("尺寸", "${def.cols}×${def.rows}") { step = 2 }
                }

                EdSection("代码")
                EdGroup {
                    EdRow("网页结构", "${def.html.length} 字") { codeKind = 1 }
                    EdDivider()
                    EdRow("样式", "${def.css.length} 字") { codeKind = 2 }
                    EdDivider()
                    EdRow("脚本", "${def.js.length} 字") { codeKind = 3 }
                }

                EdSection("用户可填的内容")
                EdGroup {
                    def.fields.forEachIndexed { i, f ->
                        EdRow(f.label.ifBlank { f.key }, f.key) {
                            selKind = 0
                            selIndex = i
                            step = 10
                        }
                        EdDivider()
                    }
                    EdRow("添加", "") { startKv(0, -1) }
                }

                EdSection("用户可换的图片")
                EdGroup {
                    def.images.forEachIndexed { i, f ->
                        EdRow(f.label.ifBlank { f.key }, f.key) {
                            selKind = 1
                            selIndex = i
                            step = 10
                        }
                        EdDivider()
                    }
                    EdRow("添加", "") { startKv(1, -1) }
                }

                Spacer(Modifier.height(16.dp))
                EdGroup {
                    EdRow("删除组件", "", destructive = true) { step = 20 }
                }
                Spacer(Modifier.height(32.dp))
            }
        }

        IosActionSheet(
            visible = step == 2,
            actions = (1..HOME_COLUMNS).map { n ->
                SheetAction(title = "宽 $n 格", selected = def.cols == n) {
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
                SheetAction(title = "高 $n 格", selected = def.rows == n) {
                    step = 0
                    val d = CwLibrary.find(defId)
                    if (d != null) CwLibrary.replace(d.copy(cols = pendCols, rows = n))
                }
            },
            cancelText = "取消",
            onDismiss = { step = 0 },
        )

        IosActionSheet(
            visible = step == 10,
            actions = listOf(
                SheetAction(title = "编辑") {
                    step = 0
                    startKv(selKind, selIndex)
                },
                SheetAction(title = "删除", destructive = true) {
                    step = 0
                    val d = CwLibrary.find(defId)
                    if (d != null) {
                        if (selKind == 0 && selIndex in d.fields.indices) {
                            val list = d.fields.toMutableList()
                            list.removeAt(selIndex)
                            CwLibrary.replace(d.copy(fields = list))
                        } else if (selKind == 1 && selIndex in d.images.indices) {
                            val list = d.images.toMutableList()
                            list.removeAt(selIndex)
                            CwLibrary.replace(d.copy(images = list))
                        }
                    }
                },
            ),
            cancelText = "取消",
            onDismiss = { step = 0 },
        )

        IosActionSheet(
            visible = step == 20,
            actions = listOf(
                SheetAction(title = "删除组件", destructive = true) {
                    step = 0
                    CwLibrary.remove(defId)
                    onBack()
                },
            ),
            cancelText = "取消",
            onDismiss = { step = 0 },
        )

        IosTextEditDialog(
            visible = nameOpen,
            title = "组件名称",
            values = listOf(def.name),
            maxLength = 1000,
            cancelText = "取消",
            saveText = "保存",
            resetText = "恢复默认",
            onSave = { lines ->
                val name = (lines.firstOrNull() ?: "").trim()
                val d = CwLibrary.find(defId)
                if (d != null) CwLibrary.replace(d.copy(name = name.ifBlank { CwCodec.DefaultName }))
                nameOpen = false
            },
            onReset = {
                val d = CwLibrary.find(defId)
                if (d != null) CwLibrary.replace(d.copy(name = CwCodec.DefaultName))
                nameOpen = false
            },
            onDismiss = { nameOpen = false },
        )

        IosCodeEditDialog(
            visible = codeKind != 0,
            title = when (codeKind) {
                1 -> "网页结构"
                2 -> "样式"
                else -> "脚本"
            },
            text = when (codeKind) {
                1 -> def.html
                2 -> def.css
                else -> def.js
            },
            maxLength = 200_000,
            saveText = "保存",
            cancelText = "取消",
            validate = { _ -> null },
            onSave = { code ->
                val d = CwLibrary.find(defId)
                if (d != null) {
                    when (codeKind) {
                        1 -> CwLibrary.replace(d.copy(html = code))
                        2 -> CwLibrary.replace(d.copy(css = code))
                        3 -> CwLibrary.replace(d.copy(js = code))
                    }
                }
                codeKind = 0
            },
            onDismiss = { codeKind = 0 },
        )

        if (kvOpen) {
            val lastStage = if (selKind == 0) 2 else 1
            key(kvStage, kvNonce) {
                IosTextEditDialog(
                    visible = true,
                    title = when (kvStage) {
                        0 -> if (selKind == 0) "内容名称（英文或数字）" else "图片名称（英文或数字）"
                        1 -> "显示的名字"
                        else -> "默认内容"
                    },
                    values = listOf(
                        when (kvStage) {
                            0 -> kvKey
                            1 -> kvLabel
                            else -> kvInit
                        },
                    ),
                    maxLength = if (kvStage == 2) 2000 else 60,
                    cancelText = "取消",
                    saveText = if (kvStage == lastStage) "保存" else "下一步",
                    resetText = "清空",
                    onSave = { lines ->
                        val v = lines.firstOrNull() ?: ""
                        if (kvStage == 0) {
                            val clean = v.trim()
                            val d = CwLibrary.find(defId)
                            val dup = d != null && (
                                d.fields.withIndex().any { (i, f) -> f.key == clean && !(selKind == 0 && i == selIndex) } ||
                                    d.images.withIndex().any { (i, f) -> f.key == clean && !(selKind == 1 && i == selIndex) }
                                )
                            if (!KeyPattern.matches(clean)) {
                                showToast("名称只能用英文、数字和下划线")
                            } else if (dup) {
                                showToast("名称重复了")
                            } else {
                                kvKey = clean
                                kvStage = 1
                            }
                        } else if (kvStage == 1) {
                            kvLabel = v.trim().ifBlank { kvKey }
                            if (selKind == 0) {
                                kvStage = 2
                            } else {
                                finishKv(kvKey, kvLabel, "")
                            }
                        } else {
                            kvInit = v
                            finishKv(kvKey, kvLabel, kvInit)
                        }
                    },
                    onReset = {
                        when (kvStage) {
                            0 -> kvKey = ""
                            1 -> kvLabel = ""
                            else -> kvInit = ""
                        }
                        kvNonce += 1
                    },
                    onDismiss = { kvOpen = false },
                )
            }
        }

        IosToast(
            visible = toastVisible,
            text = toastText,
            onDismiss = { toastVisible = false },
        )
    }
}

@Composable
private fun EdTextButton(text: String, onClick: () -> Unit) {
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
private fun EdSection(text: String) {
    val colors = IslandTheme.colors
    BasicText(
        text = text,
        modifier = Modifier.padding(start = 32.dp, top = 16.dp, bottom = 6.dp),
        style = TextStyle(color = colors.label.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
private fun EdGroup(content: @Composable ColumnScope.() -> Unit) {
    val colors = IslandTheme.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.secondaryBackground),
        content = content,
    )
}

@Composable
private fun EdDivider() {
    val colors = IslandTheme.colors
    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(colors.separator))
}

@Composable
private fun EdRow(title: String, value: String, destructive: Boolean = false, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = if (destructive) colors.red else if (title == "添加") colors.accent else colors.label,
                fontSize = 16.sp,
            ),
        )
        if (value.isNotEmpty()) {
            BasicText(
                text = value,
                modifier = Modifier.widthIn(max = 160.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = colors.secondaryLabel, fontSize = 15.sp),
            )
        }
    }
}
