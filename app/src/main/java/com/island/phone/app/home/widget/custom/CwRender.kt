package com.island.phone.app.home.widget.custom

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.island.phone.data.files.ImageSourceLoader
import kotlinx.coroutines.channels.Channel

// 界面状态：把运行层和 Compose 界面连起来
internal class CwUi(
    val rt: CwRuntime,
    val baseColor: Color,
    val viewW: Float,
    val viewH: Float,
) {
    val frame = mutableStateOf(0L)
    val version = mutableStateOf(0)
    val animNodes = HashSet<DomNode>()
    val holders = HashMap<DomNode, AnimHolder>()
    val canvases = HashMap<DomNode, CwCanvasState>()
    var interactive = true
    val wake = Channel<Unit>(Channel.CONFLATED)

    init {
        rt.onChange = {
            version.value = version.value + 1
            wake.trySend(Unit)
        }
    }

    fun wakeUp() {
        wake.trySend(Unit)
    }

    fun afterEvent() {
        frame.value = System.nanoTime()
        wake.trySend(Unit)
    }
}

@Composable
internal fun rememberCwBitmap(source: String): ImageBitmap? {
    val context = LocalContext.current.applicationContext
    val state = produceState<ImageBitmap?>(
        initialValue = if (source.isBlank()) null else ImageSourceLoader.peek(source)?.asImageBitmap(),
        key1 = source,
    ) {
        if (source.isBlank()) {
            value = null
            return@produceState
        }
        val cached = ImageSourceLoader.peek(source)
        if (cached != null) {
            value = cached.asImageBitmap()
            return@produceState
        }
        value = ImageSourceLoader.load(context, source)?.asImageBitmap()
    }
    return state.value
}

// ---------- 读样式的小帮手 ----------

private class St(val m: Map<String, String>, val ctx: LenCtx, val color: Color) {
    fun s(k: String): String? = m[k]?.trim()
    fun len(k: String): Len? = parseLen(m[k], ctx)
    fun num(k: String, def: Float): Float = m[k]?.trim()?.toFloatOrNull() ?: def
    fun px(k: String): Float = len(k)?.px ?: 0f
}

private val HiddenTags = setOf("head", "meta", "link", "title", "script", "style", "template", "noscript")
private val InlineTags = setOf(
    "span", "a", "b", "i", "em", "strong", "small", "code", "u", "s", "mark", "label", "sub", "sup", "abbr",
    "font", "time", "q", "cite", "del", "ins", "kbd", "var", "samp", "br", "big", "strike", "tt",
)
private val ReplacedTags = setOf("img", "button", "input", "select", "textarea", "canvas", "svg", "video", "audio", "progress", "meter")
private val MonoNames = setOf("monospace", "ui-monospace", "courier", "courier new", "menlo", "consolas", "monaco", "sf mono")
private val SerifNames = setOf("serif", "georgia", "times", "times new roman", "songti sc", "stsong", "kaiti", "stkaiti", "noto serif")

private fun displayOf(node: DomNode, cs: Map<String, String>): String {
    if (node.attrs.containsKey("hidden") && cs["display"] == null) return "none"
    if (node.tag == "input" && node.attrs["type"]?.lowercase() == "hidden") return "none"
    val d = cs["display"]?.trim()?.lowercase()
    if (d != null) {
        return when (d) {
            "none", "block", "inline", "inline-block", "flex", "inline-flex", "grid", "inline-grid", "contents" -> d
            else -> "block"
        }
    }
    return when {
        node.tag in ReplacedTags -> "inline-block"
        node.tag in InlineTags -> "inline"
        else -> "block"
    }
}

private const val L_BLOCK = 0
private const val L_INLINE = 1
private const val L_IB = 2
private const val L_ABS = 3
private const val L_NONE = 4

private fun levelOf(ui: CwUi, n: DomNode): Int {
    if (n.isText) return L_INLINE
    if (n.tag in HiddenTags) return L_NONE
    val cs = ui.rt.computed().of(n)
    if (cs.isEmpty()) return L_NONE
    val disp = displayOf(n, cs)
    if (disp == "none") return L_NONE
    val pos = cs["position"]
    if (pos == "absolute" || pos == "fixed") return L_ABS
    return when (disp) {
        "inline" -> L_INLINE
        "inline-block", "inline-flex", "inline-grid" -> L_IB
        else -> L_BLOCK
    }
}

private fun ctxOf(cs: Map<String, String>, ui: CwUi): LenCtx =
    LenCtx(cs["font-size"]?.removeSuffix("px")?.toFloatOrNull() ?: 16f, ui.viewW, ui.viewH)

private fun borderW(cs: Map<String, String>, ctx: LenCtx, side: String): Float {
    val style = cs["border-$side-style"]?.trim()?.lowercase()
    if (style == null || style == "none" || style == "hidden") return 0f
    val raw = cs["border-$side-width"]?.trim()?.lowercase() ?: return 0f
    return when (raw) {
        "thin" -> 1f
        "medium" -> 3f
        "thick" -> 5f
        else -> parseLen(raw, ctx)?.px ?: 0f
    }
}

private fun parseAspect(raw: String?): Float {
    if (raw == null) return 0f
    val p = raw.split('/')
    val a = p[0].trim().toFloatOrNull() ?: return 0f
    val b = p.getOrNull(1)?.trim()?.toFloatOrNull() ?: 1f
    return if (b == 0f) 0f else a / b
}

private fun parseLine(raw: String?): IntArray {
    if (raw == null) return intArrayOf(0, 1)
    val parts = raw.split('/').map { it.trim().lowercase() }
    val a = parts[0]
    if (a.startsWith("span")) return intArrayOf(0, a.removePrefix("span").trim().toIntOrNull() ?: 1)
    val start = a.toIntOrNull() ?: return intArrayOf(0, 1)
    val b = parts.getOrNull(1) ?: return intArrayOf(start, 1)
    if (b.startsWith("span")) return intArrayOf(start, b.removePrefix("span").trim().toIntOrNull() ?: 1)
    val end = b.toIntOrNull() ?: return intArrayOf(start, 1)
    return intArrayOf(start, maxOf(1, end - start))
}

private fun marginLen(cs: Map<String, String>, k: String, ctx: LenCtx): Len? {
    val v = cs[k]?.trim()?.lowercase() ?: return Len.Zero
    if (v == "auto") return null
    return parseLen(v, ctx) ?: Len.Zero
}

private fun buildItem(st: St, node: DomNode, display: String, defaultW: Float?, defaultH: Float?): Item {
    val cs = st.m
    val bw = floatArrayOf(borderW(cs, st.ctx, "top"), borderW(cs, st.ctx, "right"), borderW(cs, st.ctx, "bottom"), borderW(cs, st.ctx, "left"))
    val extraW = st.px("padding-left") + st.px("padding-right") + bw[1] + bw[3]
    val extraH = st.px("padding-top") + st.px("padding-bottom") + bw[0] + bw[2]
    val replaced = node.tag in ReplacedTags
    val colLine = parseLine(cs["grid-column"])
    val rowLine = parseLine(cs["grid-row"])
    var w = st.len("width")
    var h = st.len("height")
    if (w == null && defaultW != null) w = Len(defaultW, 0f)
    if (h == null && defaultH != null) h = Len(defaultH, 0f)
    val pos = cs["position"] ?: "static"
    val boxSizing = (cs["box-sizing"] ?: "content-box").lowercase()
    return Item(
        w = w,
        h = h,
        minW = st.len("min-width"),
        maxW = st.len("max-width"),
        minH = st.len("min-height"),
        maxH = st.len("max-height"),
        mL = marginLen(cs, "margin-left", st.ctx),
        mR = marginLen(cs, "margin-right", st.ctx),
        mT = marginLen(cs, "margin-top", st.ctx),
        mB = marginLen(cs, "margin-bottom", st.ctx),
        extraW = extraW,
        extraH = extraH,
        contentBox = boxSizing != "border-box",
        grow = st.num("flex-grow", 0f),
        shrink = st.num("flex-shrink", 1f),
        basis = st.len("flex-basis"),
        alignSelf = st.s("align-self")?.lowercase() ?: "auto",
        position = if (pos == "relative" || pos == "absolute" || pos == "fixed") pos else "static",
        top = st.len("top"),
        right = st.len("right"),
        bottom = st.len("bottom"),
        left = st.len("left"),
        order = st.num("order", 0f).toInt(),
        colSpan = colLine[1],
        rowSpan = rowLine[1],
        colStart = colLine[0],
        rowStart = rowLine[0],
        aspect = parseAspect(cs["aspect-ratio"]),
        fill = !replaced && (display == "block" || display == "flex" || display == "grid"),
    )
}

private fun buildSpec(st: St, display: String, mode: Int): BoxSpec {
    val cs = st.m
    val bt = borderW(cs, st.ctx, "top")
    val br = borderW(cs, st.ctx, "right")
    val bb = borderW(cs, st.ctx, "bottom")
    val bl = borderW(cs, st.ctx, "left")
    val dir = (cs["flex-direction"] ?: "row").lowercase()
    val wrapV = (cs["flex-wrap"] ?: "nowrap").lowercase()
    return BoxSpec(
        mode = mode,
        padL = st.px("padding-left") + bl,
        padT = st.px("padding-top") + bt,
        padR = st.px("padding-right") + br,
        padB = st.px("padding-bottom") + bb,
        flexRow = !dir.startsWith("column"),
        reverse = dir.endsWith("reverse"),
        wrap = wrapV != "nowrap",
        justify = (cs["justify-content"] ?: "flex-start").lowercase(),
        alignItems = (cs["align-items"] ?: "stretch").lowercase(),
        alignContent = (cs["align-content"] ?: "stretch").lowercase(),
        rowGap = st.len("row-gap"),
        colGap = st.len("column-gap"),
        gridCols = cs["grid-template-columns"],
        gridRows = cs["grid-template-rows"],
        gridAutoRows = cs["grid-auto-rows"],
        textAlign = (cs["text-align"] ?: "left").lowercase(),
        ctx = st.ctx,
    )
}

private fun buildDecor(st: St): Decor {
    val cs = st.m
    val bg = parseColorValue(cs["background-color"], st.color)
    val grads = ArrayList<Gradient>()
    var url: String? = null
    val bgImage = cs["background-image"]
    if (bgImage != null) {
        for (layer in splitTopLevel(bgImage, ',')) {
            val l = layer.trim()
            if (l.lowercase().startsWith("url(")) {
                if (url == null) url = parseUrl(l)
            } else {
                val g = parseGradient(l, st.color, st.ctx)
                if (g != null) grads.add(g)
            }
        }
    }
    val radii = listOf("top-left", "top-right", "bottom-right", "bottom-left").map { st.len("border-$it-radius") ?: Len.Zero }
    val sides = listOf("top", "right", "bottom", "left")
    return Decor(
        bg = bg,
        grads = grads,
        bgUrl = url,
        bgSize = cs["background-size"],
        bgPos = cs["background-position"],
        bgRepeat = (cs["background-repeat"] ?: "repeat").lowercase(),
        radii = radii,
        bw = FloatArray(4) { borderW(cs, st.ctx, sides[it]) },
        bColors = sides.map { parseColorValue(cs["border-$it-color"], st.color) ?: st.color },
        bStyles = sides.map { (cs["border-$it-style"] ?: "solid").lowercase() },
        shadows = parseShadows(cs["box-shadow"], st.color, st.ctx),
        clipPath = cs["clip-path"],
        ctx = st.ctx,
    )
}

// ---------- 文字样式 ----------

private fun fontFamilyOf(raw: String?): FontFamily {
    if (raw == null) return FontFamily.Default
    for (part in raw.split(',')) {
        val n = part.trim().trim('"', '\'').lowercase()
        if (n in MonoNames) return FontFamily.Monospace
        if (n in SerifNames) return FontFamily.Serif
        if (n == "cursive") return FontFamily.Cursive
        if (n == "sans-serif" || n == "system-ui" || n == "-apple-system") return FontFamily.SansSerif
    }
    return FontFamily.Default
}

private fun weightOf(raw: String?): FontWeight {
    val v = raw?.trim()?.lowercase() ?: return FontWeight.Normal
    return when (v) {
        "normal" -> FontWeight.Normal
        "bold", "bolder" -> FontWeight.Bold
        "lighter" -> FontWeight.Light
        else -> FontWeight((v.toIntOrNull() ?: 400).coerceIn(1, 1000))
    }
}

private fun decorationOf(raw: String?): TextDecoration? {
    val v = raw?.lowercase() ?: return null
    val under = v.contains("underline")
    val line = v.contains("line-through")
    return when {
        under && line -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
        under -> TextDecoration.Underline
        line -> TextDecoration.LineThrough
        else -> null
    }
}

private fun alignOf(raw: String?): TextAlign = when (raw?.trim()?.lowercase()) {
    "center" -> TextAlign.Center
    "right" -> TextAlign.Right
    "end" -> TextAlign.End
    "justify" -> TextAlign.Justify
    else -> TextAlign.Left
}

private fun textShadowOf(st: St, density: Density): Shadow? {
    val raw = st.s("text-shadow") ?: return null
    val l = parseShadows(raw, st.color, st.ctx).firstOrNull() ?: return null
    val d = density.density
    return Shadow(l.color, Offset(l.dx * d, l.dy * d), l.blur * d)
}

private fun textStyleOf(st: St, density: Density): TextStyle {
    val fontPx = st.ctx.fontPx
    fun sp(px: Float): TextUnit = with(density) { px.dp.toSp() }
    val lh = st.s("line-height")?.lowercase()
    val lineHeight: TextUnit = when {
        lh == null || lh == "normal" -> TextUnit.Unspecified
        lh.toFloatOrNull() != null -> sp(lh.toFloat() * fontPx)
        else -> parseLen(lh, st.ctx)?.let { sp(it.px + it.pct * fontPx / 100f) } ?: TextUnit.Unspecified
    }
    val ls = st.len("letter-spacing")
    return TextStyle(
        color = st.color,
        fontSize = sp(fontPx),
        fontWeight = weightOf(st.s("font-weight")),
        fontStyle = if (st.s("font-style")?.lowercase()?.startsWith("italic") == true || st.s("font-style")?.lowercase() == "oblique") FontStyle.Italic else FontStyle.Normal,
        fontFamily = fontFamilyOf(st.s("font-family")),
        letterSpacing = if (ls == null) TextUnit.Unspecified else sp(ls.px),
        textDecoration = decorationOf(st.s("text-decoration")),
        textAlign = alignOf(st.s("text-align")),
        lineHeight = lineHeight,
        shadow = textShadowOf(st, density),
    )
}

private fun spanStyleOf(st: St, tag: String, density: Density): SpanStyle {
    val fontPx = st.ctx.fontPx
    val ls = st.len("letter-spacing")
    val bgc = parseColorValue(st.s("background-color"), st.color)
    return SpanStyle(
        color = st.color,
        fontSize = with(density) { fontPx.dp.toSp() },
        fontWeight = weightOf(st.s("font-weight")),
        fontStyle = if (st.s("font-style")?.lowercase()?.startsWith("italic") == true) FontStyle.Italic else FontStyle.Normal,
        fontFamily = fontFamilyOf(st.s("font-family")),
        letterSpacing = if (ls == null) TextUnit.Unspecified else with(density) { ls.px.dp.toSp() },
        textDecoration = decorationOf(st.s("text-decoration")),
        background = if (bgc == null || bgc.alpha == 0f) Color.Unspecified else bgc,
        shadow = textShadowOf(st, density),
        baselineShift = when (tag) {
            "sup" -> BaselineShift.Superscript
            "sub" -> BaselineShift.Subscript
            else -> null
        },
    )
}

// ---------- 把子节点分成“块”和“行内串” ----------

private sealed class Piece
private class ElemPiece(val node: DomNode) : Piece()
private class RunPiece(val nodes: List<DomNode>, val prefix: String) : Piece()

private fun expandContents(ui: CwUi, parent: DomNode, out: MutableList<DomNode>) {
    for (c in parent.children) {
        if (!c.isText && c.tag !in HiddenTags) {
            val cs = ui.rt.computed().of(c)
            if (cs.isNotEmpty() && displayOf(c, cs) == "contents") {
                expandContents(ui, c, out)
                continue
            }
        }
        out.add(c)
    }
}

private fun isBlank(s: String): Boolean = s.all { it.isWhitespace() }

private fun runHasContent(nodes: List<DomNode>): Boolean = nodes.any { !it.isText || !isBlank(it.text) }

private fun buildPieces(ui: CwUi, node: DomNode, blockify: Boolean, prefix: String): List<Piece> {
    val flat = ArrayList<DomNode>()
    expandContents(ui, node, flat)
    val pieces = ArrayList<Piece>()
    var run = ArrayList<DomNode>()
    var pfx = prefix
    fun flush() {
        if (run.isNotEmpty() && runHasContent(run)) {
            pieces.add(RunPiece(ArrayList(run), pfx))
            pfx = ""
        }
        run = ArrayList()
    }
    for (c in flat) {
        val lv = levelOf(ui, c)
        if (lv == L_NONE) continue
        if (blockify) {
            if (c.isText) {
                if (!isBlank(c.text)) pieces.add(RunPiece(listOf(c), ""))
            } else {
                pieces.add(ElemPiece(c))
            }
            continue
        }
        when (lv) {
            L_ABS, L_BLOCK -> {
                flush()
                pieces.add(ElemPiece(c))
            }
            else -> run.add(c)
        }
    }
    flush()
    return pieces
}

private fun listMarker(ui: CwUi, node: DomNode, cs: Map<String, String>): String {
    if (node.tag != "li") return ""
    val ls = ((cs["list-style-type"] ?: "") + " " + (cs["list-style"] ?: "")).lowercase()
    if (ls.contains("none")) return ""
    val parent = node.parent ?: return ""
    if (parent.tag == "ol") {
        val idx = parent.elementChildren().filter { it.tag == "li" }.indexOf(node) + 1
        return "$idx. "
    }
    if (parent.tag == "ul") return "\u2022 "
    return ""
}

// 把一串行内节点压成带样式的文字（处理空白、换行）
private fun flattenRun(
    ui: CwUi,
    nodes: List<DomNode>,
    prefix: String,
    density: Density,
    baseColor: Color,
): AnnotatedString? {
    val sb = StringBuilder()
    val spans = ArrayList<Triple<Int, Int, SpanStyle>>()
    sb.append(prefix)

    fun addText(node: DomNode) {
        val parentCs = node.parent?.let { ui.rt.computed().of(it) } ?: emptyMap()
        val ws = (parentCs["white-space"] ?: "normal").lowercase()
        var raw = node.text
        when (parentCs["text-transform"]?.lowercase()) {
            "uppercase" -> raw = raw.uppercase()
            "lowercase" -> raw = raw.lowercase()
            "capitalize" -> raw = raw.split(' ').joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercaseChar() } }
        }
        if (ws == "pre" || ws == "pre-wrap" || ws == "break-spaces") {
            sb.append(raw)
            return
        }
        val keepNl = ws == "pre-line"
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\n' && keepNl) {
                if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') sb.setLength(sb.length - 1)
                sb.append('\n')
                i++
                while (i < raw.length && raw[i].isWhitespace() && raw[i] != '\n') i++
                continue
            }
            if (ch.isWhitespace()) {
                while (i < raw.length && raw[i].isWhitespace() && !(keepNl && raw[i] == '\n')) i++
                val last = if (sb.isEmpty()) '\n' else sb[sb.length - 1]
                if (last != ' ' && last != '\n') sb.append(' ')
                continue
            }
            sb.append(ch)
            i++
        }
    }

    fun walk(list: List<DomNode>) {
        for (n in list) {
            if (n.isText) {
                addText(n)
                continue
            }
            if (n.tag in HiddenTags) continue
            if (n.tag == "br") {
                if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') sb.setLength(sb.length - 1)
                sb.append('\n')
                continue
            }
            val cs = ui.rt.computed().of(n)
            if (cs.isEmpty() || displayOf(n, cs) == "none") continue
            val start = sb.length
            walk(n.children)
            val end = sb.length
            if (end > start) {
                val ctx = ctxOf(cs, ui)
                val color = parseColorValue(cs["color"], baseColor) ?: baseColor
                spans.add(Triple(start, end, spanStyleOf(St(cs, ctx, color), n.tag, density)))
            }
        }
    }
    walk(nodes)
    while (sb.isNotEmpty() && (sb[sb.length - 1] == ' ')) sb.setLength(sb.length - 1)
    if (sb.isEmpty()) return null
    val text = sb.toString()
    return buildAnnotatedString {
        append(text)
        for ((s, e, style) in spans) {
            val ee = minOf(e, text.length)
            if (s < ee) addStyle(style, s, ee)
        }
    }
}

// ---------- 界面入口 ----------

@Composable
internal fun CwRoot(ui: CwUi, modifier: Modifier = Modifier) {
    val ver = ui.version.value
    Box(modifier, propagateMinConstraints = true) {
        CwElement(ui, ui.rt.body, ver)
    }
}

private fun parseOrigin(raw: String?, ctx: LenCtx): Array<Len?> {
    val toks = splitSpaces(raw ?: "50% 50%")
    fun one(t: String?, horizontal: Boolean): Len? {
        if (t == null) return Len(0f, 50f)
        return when (t.lowercase()) {
            "left", "top" -> Len(0f, 0f)
            "center" -> Len(0f, 50f)
            "right", "bottom" -> Len(0f, 100f)
            else -> parseLen(t, ctx) ?: Len(0f, 50f)
        }
    }
    var a = toks.getOrNull(0)
    var b = toks.getOrNull(1)
    if (a != null && (a.lowercase() == "top" || a.lowercase() == "bottom") && b != null) {
        val tmp = a
        a = b
        b = tmp
    }
    return arrayOf(one(a, true), one(b, false))
}

@Composable
private fun LeafBox(modifier: Modifier, natW: Float?, natH: Float?) {
    Layout(content = {}, modifier = modifier) { _, c ->
        val dd = density
        val nw = (natW ?: 0f) * dd
        val nh = (natH ?: 0f) * dd
        val tw = c.hasBoundedWidth && c.minWidth == c.maxWidth
        val th = c.hasBoundedHeight && c.minHeight == c.maxHeight
        val w: Int
        val h: Int
        if (tw && th) {
            w = c.maxWidth
            h = c.maxHeight
        } else if (tw) {
            w = c.maxWidth
            h = if (natW != null && natH != null && natW > 0f) c.constrainHeight(Math.round(w * natH / natW)) else c.constrainHeight(Math.round(nh))
        } else if (th) {
            h = c.maxHeight
            w = if (natW != null && natH != null && natH > 0f) c.constrainWidth(Math.round(h * natW / natH)) else c.constrainWidth(Math.round(nw))
        } else {
            w = c.constrainWidth(Math.round(nw))
            h = c.constrainHeight(Math.round(nh))
        }
        layout(w, h) {}
    }
}

private fun DrawScope.drawFitImage(bmp: ImageBitmap, outline: Outline, fit: String, pos: String?, d: Float) {
    val w = size.width
    val h = size.height
    val bw = bmp.width.toFloat()
    val bh = bmp.height.toFloat()
    if (bw <= 0f || bh <= 0f || w <= 0f || h <= 0f) return
    var dw = w
    var dh = h
    when (fit) {
        "contain" -> {
            val s = minOf(w / bw, h / bh)
            dw = bw * s
            dh = bh * s
        }
        "cover" -> {
            val s = maxOf(w / bw, h / bh)
            dw = bw * s
            dh = bh * s
        }
        "none" -> {
            dw = bw
            dh = bh
        }
        "scale-down" -> {
            val s = minOf(1f, minOf(w / bw, h / bh))
            dw = bw * s
            dh = bh * s
        }
    }
    val toks = splitSpaces(pos ?: "50% 50%")
    fun at(t: String?, free: Float): Float {
        val v = t?.lowercase() ?: return free / 2f
        return when (v) {
            "left", "top" -> 0f
            "center" -> free / 2f
            "right", "bottom" -> free
            else -> if (v.endsWith("%")) (v.removeSuffix("%").toFloatOrNull() ?: 50f) / 100f * free else (v.removeSuffix("px").toFloatOrNull() ?: 0f) * d
        }
    }
    val x = at(toks.getOrNull(0), w - dw)
    val y = at(toks.getOrNull(1) ?: toks.getOrNull(0)?.let { if (it.lowercase() == "center") "center" else "50%" }, h - dh)
    clipPath(outlinePath(outline)) {
        drawImage(
            bmp,
            srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
            srcSize = IntSize(bmp.width, bmp.height),
            dstOffset = androidx.compose.ui.unit.IntOffset(Math.round(x), Math.round(y)),
            dstSize = IntSize(Math.round(dw), Math.round(dh)),
        )
    }
}

private fun DrawScope.drawCheckControl(radio: Boolean, checked: Boolean, accent: Color, label: Color, d: Float) {
    val w = size.width
    val h = size.height
    val gray = Color(0xFF8E8E93)
    if (radio) {
        val r = minOf(w, h) / 2f
        val c = Offset(w / 2f, h / 2f)
        if (checked) {
            drawCircle(accent, r, c)
            drawCircle(Color.White, r * 0.38f, c)
        } else {
            drawCircle(gray, r - 0.75f * d, c, style = Stroke(1.5f * d))
        }
    } else {
        val rad = CornerRadius(3f * d, 3f * d)
        if (checked) {
            drawRoundRect(accent, Offset.Zero, Size(w, h), rad)
            val p = Path()
            p.moveTo(w * 0.22f, h * 0.52f)
            p.lineTo(w * 0.42f, h * 0.72f)
            p.lineTo(w * 0.78f, h * 0.30f)
            drawPath(p, Color.White, style = Stroke(2f * d))
        } else {
            drawRoundRect(gray, Offset(0.75f * d, 0.75f * d), Size(w - 1.5f * d, h - 1.5f * d), rad, style = Stroke(1.5f * d))
        }
    }
    if (label == Color.Unspecified) return
}

@Composable
internal fun CwElement(ui: CwUi, node: DomNode, ver: Int) {
    val rt = ui.rt
    if (node.tag in HiddenTags || node.isText) return
    val cs0 = rt.computed().of(node)
    if (cs0.isEmpty()) return
    val display = displayOf(node, cs0)
    if (display == "none" || display == "contents") return
    val density = LocalDensity.current
    val d = density.density
    val color0 = parseColorValue(cs0["color"], ui.baseColor) ?: ui.baseColor
    val ctx0 = ctxOf(cs0, ui)

    var cs: Map<String, String> = cs0
    val anims = parseAnimations(cs0)
    val trans = parseTransitions(cs0)
    if (anims.isNotEmpty() || trans.isNotEmpty()) {
        @Suppress("UNUSED_VARIABLE")
        val tick = ui.frame.value
        val holder = ui.holders.getOrPut(node) { AnimHolder() }
        val res = resolveAnimated(
            holder, cs0, anims, trans, rt.sheet.keyframes, rt.animEpoch[node] ?: 0,
            System.currentTimeMillis(), ctx0, color0,
        )
        cs = res.style
        val active = res.active
        SideEffect {
            if (active) {
                if (ui.animNodes.add(node)) ui.wakeUp()
            } else {
                ui.animNodes.remove(node)
            }
        }
    } else {
        SideEffect {
            if (ui.animNodes.isNotEmpty()) ui.animNodes.remove(node)
        }
    }

    val st = St(cs, ctxOf(cs, ui), parseColorValue(cs["color"], ui.baseColor) ?: ui.baseColor)
    val tag = node.tag
    val inputType = (node.attrs["type"] ?: "text").lowercase()
    val isCheck = tag == "input" && (inputType == "checkbox" || inputType == "radio")
    val isTextField = (tag == "input" && !isCheck && inputType != "button" && inputType != "submit" && inputType != "reset" && inputType != "range" && inputType != "color") || tag == "textarea"
    val isCanvas = tag == "canvas"
    val isImg = tag == "img"
    val isLeaf = isImg || isCanvas || isCheck || tag == "svg" || tag == "progress" || tag == "meter" || tag == "video" || tag == "audio" || tag == "select" || (tag == "input" && inputType == "range")

    val attrW = node.attrs["width"]?.trim()?.removeSuffix("px")?.toFloatOrNull()
    val attrH = node.attrs["height"]?.trim()?.removeSuffix("px")?.toFloatOrNull()
    val src = if (isImg) node.attrs["src"] ?: "" else ""
    val imgBmp = if (isImg) rememberCwBitmap(src) else null
    var natW: Float? = null
    var natH: Float? = null
    if (isImg) {
        natW = attrW ?: imgBmp?.width?.toFloat()
        natH = attrH ?: imgBmp?.height?.toFloat()
    } else if (isCanvas) {
        natW = attrW ?: 300f
        natH = attrH ?: 150f
    } else if (isCheck) {
        natW = 16f
        natH = 16f
    } else if (tag == "svg") {
        natW = attrW ?: 300f
        natH = attrH ?: 150f
    } else if (tag == "progress") {
        natW = 160f
        natH = 8f
    }
    val defaultW = if (isTextField && st.len("width") == null) (if (tag == "textarea") 200f else 150f) else null
    var item = buildItem(st, node, display, if (isLeaf) natW else defaultW, if (isLeaf && !isImg) natH else null)
    if (isImg && item.w == null && item.maxW == null) {
        item = Item(
            w = item.w, h = item.h, minW = item.minW, maxW = Len(0f, 100f), minH = item.minH, maxH = item.maxH,
            mL = item.mL, mR = item.mR, mT = item.mT, mB = item.mB, extraW = item.extraW, extraH = item.extraH,
            contentBox = item.contentBox, grow = item.grow, shrink = item.shrink, basis = item.basis,
            alignSelf = item.alignSelf, position = item.position, top = item.top, right = item.right,
            bottom = item.bottom, left = item.left, order = item.order, colSpan = item.colSpan, rowSpan = item.rowSpan,
            colStart = item.colStart, rowStart = item.rowStart, aspect = item.aspect, fill = item.fill,
        )
    }
    val mode = when (display) {
        "flex", "inline-flex" -> 1
        "grid", "inline-grid" -> 2
        else -> 0
    }
    val spec = buildSpec(st, display, mode)
    val decor = buildDecor(st)
    val bgUrl = decor.bgUrl
    val bgBmp = if (bgUrl != null) rememberCwBitmap(bgUrl) else null

    val opacity = st.num("opacity", 1f) * (if (st.s("visibility")?.lowercase() == "hidden") 0f else 1f)
    val rawXf = cs["transform"]?.trim()
    val hasXf = rawXf != null && rawXf.lowercase() != "none" && rawXf.isNotEmpty()
    val xf = parseTransform(rawXf, st.ctx)
    val origin = parseOrigin(cs["transform-origin"], st.ctx)
    val ovx = (cs["overflow-x"] ?: "visible").lowercase()
    val ovy = (cs["overflow-y"] ?: "visible").lowercase()
    val clipPathText = decor.clipPath?.trim()?.takeIf { it.lowercase() != "none" }
    val clipChildren = ovx != "visible" || ovy != "visible" || clipPathText != null || (isImg && decor.radii.any { it.px > 0f || it.pct > 0f })
    val z = st.s("z-index")?.toIntOrNull() ?: 0
    val shape = CssShape(decor.radii, clipPathText, decor.ctx)
    val hasPaint = (decor.bg != null && decor.bg.alpha > 0f) || decor.grads.isNotEmpty() || bgBmp != null || decor.hasBorder
    val checked = isCheck && node.isChecked()
    val appearanceNone = (cs["appearance"] ?: cs["-webkit-appearance"] ?: "").lowercase() == "none"
    val accent = parseColorValue(cs["accent-color"], st.color) ?: Color(0xFF007AFF)
    val fit = (cs["object-fit"] ?: "fill").lowercase()
    val objPos = cs["object-position"]
    val canvasState = if (isCanvas) ui.canvases[node] else null
    val progressV = if (tag == "progress") (node.attrs["value"]?.toFloatOrNull() ?: 0f) / (node.attrs["max"]?.toFloatOrNull() ?: 1f).coerceAtLeast(0.0001f) else 0f

    var mod: Modifier = Modifier.cwItem(item)
    if (z != 0) mod = mod.zIndex(z.toFloat())
    mod = mod.onSizeChanged { rt.sizes[node] = floatArrayOf(it.width / d, it.height / d) }
    if (decor.shadows.isNotEmpty()) {
        mod = mod.drawBehind {
            drawShadows(decor.shadows, cssOutline(decor.radii, clipPathText, decor.ctx, size, d), d)
        }
    }
    if (opacity < 1f || hasXf || clipChildren) {
        mod = mod.graphicsLayer {
            alpha = opacity
            if (hasXf) {
                translationX = xf.tx.px * d + xf.tx.pct * size.width / 100f
                translationY = xf.ty.px * d + xf.ty.pct * size.height / 100f
                scaleX = xf.sx
                scaleY = xf.sy
                rotationZ = xf.rot
                val ox = origin[0] ?: Len(0f, 50f)
                val oy = origin[1] ?: Len(0f, 50f)
                val fx = if (size.width > 0f) (ox.px * d + ox.pct * size.width / 100f) / size.width else 0.5f
                val fy = if (size.height > 0f) (oy.px * d + oy.pct * size.height / 100f) / size.height else 0.5f
                transformOrigin = TransformOrigin(fx, fy)
            }
            if (clipChildren) {
                clip = true
                this.shape = shape
            }
        }
    }
    val needDraw = hasPaint || isImg || isCanvas || (isCheck && !appearanceNone) || tag == "progress"
    if (needDraw) {
        mod = mod.drawBehind {
            val outline = cssOutline(decor.radii, clipPathText, decor.ctx, size, d)
            drawBackground(decor, outline, bgBmp, d)
            if (isImg && imgBmp != null) drawFitImage(imgBmp, outline, fit, objPos, d)
            if (isCanvas) {
                @Suppress("UNUSED_VARIABLE")
                val tick = ui.frame.value
                val cv = canvasState
                if (cv != null) {
                    val bm = cv.bitmap.asImageBitmap()
                    clipPath(outlinePath(outline)) {
                        drawImage(
                            bm,
                            srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                            srcSize = IntSize(bm.width, bm.height),
                            dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                            dstSize = IntSize(Math.round(size.width), Math.round(size.height)),
                        )
                    }
                }
            }
            if (isCheck && !appearanceNone) drawCheckControl(inputType == "radio", checked, accent, Color.Unspecified, d)
            if (tag == "progress") {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(Color(0x33888888), Offset.Zero, size, r)
                drawRoundRect(accent, Offset.Zero, Size(size.width * progressV.coerceIn(0f, 1f), size.height), r)
            }
            drawBorderBox(decor, outline, d)
        }
    }
    val tappable = ui.interactive && rt.hasTapListeners(node) && st.s("pointer-events")?.lowercase() != "none"
    if (tappable) {
        mod = mod.pointerInput(node) {
            detectTapGestures(
                onPress = { off ->
                    val extra = mapOf<String, Any?>("clientX" to (off.x / d).toDouble(), "clientY" to (off.y / d).toDouble())
                    rt.setPressed(node, true)
                    for (t in listOf("pointerdown", "mousedown", "touchstart")) rt.dispatch(node, t, extra)
                    ui.afterEvent()
                    tryAwaitRelease()
                    rt.setPressed(node, false)
                    for (t in listOf("pointerup", "mouseup", "touchend")) rt.dispatch(node, t, extra)
                    ui.afterEvent()
                },
                onTap = { off ->
                    rt.tap(node, off.x / d, off.y / d)
                    ui.afterEvent()
                },
            )
        }
    }

    if (isLeaf) {
        LeafBox(mod, natW, natH)
        return
    }

    if (isTextField) {
        val ts = textStyleOf(st, density)
        val value = node.valueText ?: node.attrs["value"] ?: ""
        val ph = node.attrs["placeholder"] ?: ""
        val multi = tag == "textarea"
        Layout(
            content = {
                Box {
                    if (value.isEmpty() && ph.isNotEmpty()) {
                        BasicText(ph, style = ts.copy(color = ts.color.copy(alpha = 0.4f)))
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = { rt.setInputValue(node, it) },
                        textStyle = ts,
                        singleLine = !multi,
                        cursorBrush = SolidColor(st.color),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            modifier = mod,
        ) { ms, c -> cwMeasure(spec, ms, c) }
        return
    }

    val prefix = listMarker(ui, node, cs)
    val textBase = textStyleOf(st, density)
    val ws = (cs["white-space"] ?: "normal").lowercase()
    val nowrap = ws == "nowrap" || ws == "pre"
    val ellipsis = st.s("text-overflow")?.lowercase() == "ellipsis"
    val clamp = st.s("-webkit-line-clamp")?.toIntOrNull()
    val maxLines = clamp ?: if (nowrap && ellipsis) 1 else Int.MAX_VALUE
    val overflow = if (ellipsis || clamp != null) TextOverflow.Ellipsis else TextOverflow.Clip
    val blockify = mode == 1 || mode == 2
    val button = tag == "input" && (inputType == "button" || inputType == "submit" || inputType == "reset")

    Layout(
        content = {
            if (button) {
                val label = node.attrs["value"] ?: ""
                if (label.isNotEmpty()) BasicText(label, style = textBase, maxLines = maxLines, overflow = overflow, softWrap = !nowrap)
            } else {
                val pieces = buildPieces(ui, node, blockify, prefix)
                for (p in pieces) {
                    when (p) {
                        is ElemPiece -> CwElement(ui, p.node, ver)
                        is RunPiece -> CwRun(ui, p, st, textBase, maxLines, overflow, !nowrap, ver)
                    }
                }
            }
        },
        modifier = mod,
    ) { ms, c -> cwMeasure(spec, ms, c) }
}

private val RunSpec = BoxSpec(mode = 0, padL = 0f, padT = 0f, padR = 0f, padB = 0f)

@Composable
private fun CwRun(
    ui: CwUi,
    run: RunPiece,
    st: St,
    textBase: TextStyle,
    maxLines: Int,
    overflow: TextOverflow,
    softWrap: Boolean,
    ver: Int,
) {
    val density = LocalDensity.current
    val hasInlineBlock = run.nodes.any { !it.isText && levelOf(ui, it) == L_IB }
    if (!hasInlineBlock) {
        val text = flattenRun(ui, run.nodes, run.prefix, density, st.color) ?: return
        Layout(
            content = { BasicText(text, style = textBase, maxLines = maxLines, overflow = overflow, softWrap = softWrap) },
            modifier = Modifier.cwItem(Item(fill = true)),
        ) { ms, c -> cwMeasure(RunSpec, ms, c) }
        return
    }
    // 文字和行内块混排
    val groups = ArrayList<Any>()
    var cur = ArrayList<DomNode>()
    for (n in run.nodes) {
        if (!n.isText && levelOf(ui, n) == L_IB) {
            if (cur.isNotEmpty()) groups.add(cur)
            cur = ArrayList()
            groups.add(n)
        } else {
            cur.add(n)
        }
    }
    if (cur.isNotEmpty()) groups.add(cur)
    val flowSpec = BoxSpec(mode = 3, padL = 0f, padT = 0f, padR = 0f, padB = 0f, textAlign = (st.m["text-align"] ?: "left").lowercase(), ctx = st.ctx)
    Layout(
        content = {
            for ((gi, g) in groups.withIndex()) {
                if (g is DomNode) {
                    CwElement(ui, g, ver)
                } else {
                    @Suppress("UNCHECKED_CAST")
                    val list = g as List<DomNode>
                    val t = flattenRun(ui, list, if (gi == 0) run.prefix else "", density, st.color)
                    if (t != null) {
                        BasicText(t, modifier = Modifier.cwItem(Item(fill = false)), style = textBase, maxLines = maxLines, overflow = overflow, softWrap = softWrap)
                    } else if (gi > 0 && gi < groups.size - 1 && groups[gi - 1] is DomNode && groups[gi + 1] is DomNode) {
                        Box(Modifier.cwItem(Item(w = Len(st.ctx.fontPx * 0.28f, 0f), h = Len(1f, 0f), fill = false)))
                    }
                }
            }
        },
        modifier = Modifier.cwItem(Item(fill = true)),
    ) { ms, c -> cwMeasure(flowSpec, ms, c) }
}
