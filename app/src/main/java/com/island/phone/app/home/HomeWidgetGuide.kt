package com.island.phone.app.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.files.HomeWidgetStyleTransfer
import com.island.phone.ui.dialog.IosToast
import kotlinx.coroutines.launch

// 教程正文分成这几种块
private sealed class GuideBlock {
    class Chapter(val title: String) : GuideBlock()
    class Sub(val title: String) : GuideBlock()
    class Para(val text: String) : GuideBlock()
    class Bullet(val text: String) : GuideBlock()
    class Code(val text: String) : GuideBlock()
}

// 搜索结果：在第几块、属于哪一章、匹配到的那段文字
private class GuideHit(val blockIndex: Int, val chapter: String, val text: String)

// 把教程文件按行拆成块：## 章标题、### 小标题、- 列表、三个反引号包起来的代码、其他每行一段
private fun parseGuide(raw: String): List<GuideBlock> {
    val out = ArrayList<GuideBlock>()
    val code = StringBuilder()
    var inCode = false
    for (line in raw.lines()) {
        if (line.trimStart().startsWith("```")) {
            if (inCode) {
                out.add(GuideBlock.Code(code.toString().trimEnd('\n')))
                code.setLength(0)
                inCode = false
            } else {
                inCode = true
            }
            continue
        }
        if (inCode) {
            code.append(line).append('\n')
            continue
        }
        val t = line.trim()
        when {
            t.isEmpty() -> {}
            t.startsWith("### ") -> out.add(GuideBlock.Sub(t.removePrefix("### ")))
            t.startsWith("## ") -> out.add(GuideBlock.Chapter(t.removePrefix("## ")))
            t.startsWith("# ") -> {}
            t.startsWith("- ") -> out.add(GuideBlock.Bullet(t.removePrefix("- ")))
            else -> out.add(GuideBlock.Para(t))
        }
    }
    if (inCode && code.isNotEmpty()) out.add(GuideBlock.Code(code.toString().trimEnd('\n')))
    return out
}

private fun blockText(b: GuideBlock): String = when (b) {
    is GuideBlock.Chapter -> b.title
    is GuideBlock.Sub -> b.title
    is GuideBlock.Para -> b.text
    is GuideBlock.Bullet -> b.text
    is GuideBlock.Code -> b.text
}

// 在教程里找包含搜索词的块（不分大小写），最多给 60 条
private fun searchGuide(blocks: List<GuideBlock>, query: String): List<GuideHit> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    val out = ArrayList<GuideHit>()
    var chapter = ""
    for ((i, b) in blocks.withIndex()) {
        if (b is GuideBlock.Chapter) chapter = b.title
        var text = blockText(b)
        if (b is GuideBlock.Code) {
            val line = text.lines().firstOrNull { it.lowercase().contains(q) }
            if (line == null) continue
            text = line.trim()
        } else if (!text.lowercase().contains(q)) {
            continue
        }
        out.add(GuideHit(i, chapter, text))
        if (out.size >= 60) break
    }
    return out
}

// 搜索结果里把匹配到的字高亮
private fun hitText(text: String, query: String, color: Color): AnnotatedString {
    val q = query.trim().lowercase()
    val clean = text.replace("**", "").replace("`", "")
    val low = clean.lowercase()
    val at = low.indexOf(q)
    if (at < 0 || low.length != clean.length) return AnnotatedString(clean.take(80))
    val start = maxOf(0, at - 16)
    val end = minOf(clean.length, at + q.length + 50)
    val pre = if (start > 0) "…" else ""
    val post = if (end < clean.length) "…" else ""
    return buildAnnotatedString {
        append(pre)
        append(clean.substring(start, at))
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(clean.substring(at, at + q.length)) }
        append(clean.substring(at + q.length, end))
        append(post)
    }
}

// 行内格式：反引号包起来的显示成代码样式，两个星号包起来的加粗
private fun guideInline(text: String, codeBg: Color, codeColor: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        if (text.startsWith("**", i)) {
            val e = text.indexOf("**", i + 2)
            if (e > 0) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(i + 2, e)) }
                i = e + 2
                continue
            }
        }
        if (text[i] == '`') {
            val e = text.indexOf('`', i + 1)
            if (e > 0) {
                withStyle(
                    SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, color = codeColor),
                ) { append(text.substring(i + 1, e)) }
                i = e + 1
                continue
            }
        }
        append(text[i])
        i++
    }
}

// 自定义组件教程页：搜索、目录、正文、代码可复制、可复制全文、可导出文件
@Composable
internal fun HomeWidgetGuide(onBack: () -> Unit) {
    val colors = IslandTheme.colors
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val raw = remember {
        try {
            context.assets.open("widget_guide.md").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            ""
        }
    }
    val blocks = remember(raw) { parseGuide(raw) }
    val chapterIdx = remember(blocks) { blocks.indices.filter { blocks[it] is GuideBlock.Chapter } }
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var pendingScroll by remember { mutableStateOf(-1) }
    var toastVisible by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    val searching = query.isNotBlank()
    val hits = remember(blocks, query) { searchGuide(blocks, query) }

    val showToast: (String) -> Unit = { text ->
        toastText = text
        toastVisible = true
    }
    val copy: (String) -> Unit = { text ->
        showToast(if (HomeWidgetStyleTransfer.copyText(context, text)) "已复制" else "复制失败")
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            scope.launch {
                if (HomeWidgetStyleTransfer.write(context, uri, raw)) showToast("已保存") else showToast("保存失败")
            }
        }
    }

    // 从搜索结果点进来后，等正文显示出来再滚到那一块
    LaunchedEffect(query, pendingScroll) {
        if (query.isEmpty() && pendingScroll >= 0) {
            listState.scrollToItem(pendingScroll)
            pendingScroll = -1
        }
    }

    // 左滑/右滑返回：有搜索词先清掉搜索词，再次返回才退出教程
    BackHandler(enabled = true) {
        if (query.isNotEmpty()) {
            query = ""
            focus.clearFocus()
        } else {
            onBack()
        }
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
                    text = "组件教程",
                    modifier = Modifier.align(Alignment.Center),
                    style = TextStyle(color = colors.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                )
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GuideTextButton("返回") { onBack() }
                    Row {
                        GuideTextButton("复制") { copy(raw) }
                        GuideTextButton("导出") { exportPicker.launch("岛屿机自定义组件教程.txt") }
                    }
                }
            }

            Row(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.fill)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        BasicText(
                            text = "搜索教程",
                            style = TextStyle(color = colors.label.copy(alpha = 0.35f), fontSize = 15.sp),
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.label, fontSize = 15.sp),
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    GuidePill("清除") { query = "" }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                if (blocks.isEmpty()) {
                    item(key = "empty") {
                        BasicText(
                            text = "教程内容没有读到",
                            modifier = Modifier.padding(16.dp),
                            style = TextStyle(color = colors.label.copy(alpha = 0.4f), fontSize = 15.sp),
                        )
                    }
                } else if (searching) {
                    if (hits.isEmpty()) {
                        item(key = "none") {
                            BasicText(
                                text = "没有找到",
                                modifier = Modifier.padding(16.dp),
                                style = TextStyle(color = colors.label.copy(alpha = 0.4f), fontSize = 15.sp),
                            )
                        }
                    } else {
                        itemsIndexed(hits, key = { i, _ -> "s$i" }) { _, h ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        focus.clearFocus()
                                        pendingScroll = h.blockIndex + 1
                                        query = ""
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                if (h.chapter.isNotEmpty()) {
                                    BasicText(
                                        text = h.chapter,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(color = colors.label.copy(alpha = 0.45f), fontSize = 12.sp),
                                    )
                                }
                                BasicText(
                                    text = hitText(h.text, query, colors.accent),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                    style = TextStyle(color = colors.label, fontSize = 15.sp, lineHeight = 21.sp),
                                )
                            }
                            Box(
                                Modifier
                                    .padding(start = 16.dp)
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(colors.separator),
                            )
                        }
                    }
                } else {
                    item(key = "toc") {
                        Column(
                            Modifier
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.secondaryBackground),
                        ) {
                            chapterIdx.forEachIndexed { n, bi ->
                                val title = (blocks[bi] as GuideBlock.Chapter).title
                                if (n > 0) {
                                    Box(
                                        Modifier
                                            .padding(start = 16.dp)
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(colors.separator),
                                    )
                                }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            scope.launch { listState.animateScrollToItem(bi + 1) }
                                        }
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BasicText(
                                        text = title,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        style = TextStyle(color = colors.label, fontSize = 16.sp),
                                    )
                                    BasicText(
                                        text = "›",
                                        style = TextStyle(color = colors.secondaryLabel, fontSize = 20.sp),
                                    )
                                }
                            }
                        }
                    }
                    itemsIndexed(blocks, key = { i, _ -> "b$i" }) { _, b ->
                        when (b) {
                            is GuideBlock.Chapter -> BasicText(
                                text = b.title,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 8.dp),
                                style = TextStyle(color = colors.label, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                            )
                            is GuideBlock.Sub -> BasicText(
                                text = b.title,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                                style = TextStyle(color = colors.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                            )
                            is GuideBlock.Para -> BasicText(
                                text = guideInline(b.text, colors.fill, colors.label),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                style = TextStyle(color = colors.label, fontSize = 15.sp, lineHeight = 23.sp),
                            )
                            is GuideBlock.Bullet -> Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 3.dp, bottom = 3.dp)) {
                                BasicText(
                                    text = "•",
                                    modifier = Modifier.width(16.dp),
                                    style = TextStyle(color = colors.label, fontSize = 15.sp, lineHeight = 23.sp),
                                )
                                BasicText(
                                    text = guideInline(b.text, colors.fill, colors.label),
                                    modifier = Modifier.weight(1f),
                                    style = TextStyle(color = colors.label, fontSize = 15.sp, lineHeight = 23.sp),
                                )
                            }
                            is GuideBlock.Code -> Column(
                                Modifier
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.secondaryBackground),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    GuidePill("复制") { copy(b.text) }
                                }
                                BasicText(
                                    text = b.text,
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
                                    softWrap = false,
                                    style = TextStyle(
                                        color = colors.label,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                )
                            }
                        }
                    }
                }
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
private fun GuideTextButton(text: String, onClick: () -> Unit) {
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
private fun GuidePill(text: String, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    Box(
        Modifier
            .height(28.dp)
            .background(colors.fill, RoundedCornerShape(50))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}
