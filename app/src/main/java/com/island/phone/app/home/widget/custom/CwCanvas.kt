package com.island.phone.app.home.widget.custom

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

// 一块画布：用安卓原生位图来画，脚本里的 ctx.xxx 直接对应
internal class CwCanvasState(var widthCss: Int, var heightCss: Int, val scale: Float) {
    var bitmap: Bitmap = make()
    var ctx: CwCtx2D? = null

    private fun make(): Bitmap =
        Bitmap.createBitmap(maxOf(1, Math.round(widthCss * scale)), maxOf(1, Math.round(heightCss * scale)), Bitmap.Config.ARGB_8888)

    fun resize(w: Int, h: Int) {
        widthCss = w.coerceIn(1, 4000)
        heightCss = h.coerceIn(1, 4000)
        bitmap = make()
    }
}

internal class CwGradient(private val kind: Int, private val v: FloatArray) : JsObject() {
    private val stops = ArrayList<Pair<Float, Int>>()
    private val addStop = nf("addColorStop") { _, a ->
        val off = toNum(a.arg(0)).toFloat()
        val c = parseColorValue(toStr(a.arg(1)))
        if (!off.isNaN() && c != null) {
            stops.add(Pair(off.coerceIn(0f, 1f), c.toArgb()))
            stops.sortBy { it.first }
        }
        Undefined
    }

    override fun getProp(name: String): Any? = if (name == "addColorStop") addStop else super.getProp(name)

    fun shader(): Shader? {
        if (stops.isEmpty()) return null
        val list = ArrayList(stops)
        if (list.size == 1) list.add(list[0])
        val colors = IntArray(list.size) { list[it].second }
        val pos = FloatArray(list.size) { list[it].first }
        return when (kind) {
            0 -> LinearGradient(v[0], v[1], v[2], v[3], colors, pos, Shader.TileMode.CLAMP)
            1 -> RadialGradient(v[3], v[4], maxOf(0.01f, v[5]), colors, pos, Shader.TileMode.CLAMP)
            else -> {
                // 圆锥渐变：从 3 点钟方向开始顺时针转，起始角度用矩阵旋转
                val sweep = SweepGradient(v[1], v[2], colors, pos)
                val m = Matrix()
                m.setRotate(Math.toDegrees(v[0].toDouble()).toFloat(), v[1], v[2])
                sweep.setLocalMatrix(m)
                sweep
            }
        }
    }
}

private class DrawState {
    var fill: Any? = "#000000"
    var stroke: Any? = "#000000"
    var lineWidth = 1f
    var cap = Paint.Cap.BUTT
    var join = Paint.Join.MITER
    var miter = 10f
    var font = "10px sans-serif"
    var fontPx = 10f
    var typeface: Typeface = Typeface.DEFAULT
    var align = "start"
    var baseline = "alphabetic"
    var alpha = 1f
    var shadowBlur = 0f
    var shadowColor = 0
    var shadowX = 0f
    var shadowY = 0f
    var dash: FloatArray? = null
    var dashOffset = 0f
    var composite = "source-over"

    fun copy(): DrawState {
        val s = DrawState()
        s.fill = fill
        s.stroke = stroke
        s.lineWidth = lineWidth
        s.cap = cap
        s.join = join
        s.miter = miter
        s.font = font
        s.fontPx = fontPx
        s.typeface = typeface
        s.align = align
        s.baseline = baseline
        s.alpha = alpha
        s.shadowBlur = shadowBlur
        s.shadowColor = shadowColor
        s.shadowX = shadowX
        s.shadowY = shadowY
        s.dash = dash
        s.dashOffset = dashOffset
        s.composite = composite
        return s
    }
}

internal class CwCtx2D(private val state: CwCanvasState, private val element: Any?) : JsObject() {
    private var canvas: Canvas = Canvas(state.bitmap)
    private var bound: Bitmap = state.bitmap
    private var ds = DrawState()
    private val stack = ArrayList<DrawState>()
    private val path = Path()
    private var curX = 0f
    private var curY = 0f
    private var startX = 0f
    private var startY = 0f
    private var hasCur = false
    private val fns = HashMap<String, NativeFn>()

    init {
        canvas.scale(state.scale, state.scale)
        buildFns()
    }

    private fun cv(): Canvas {
        if (bound !== state.bitmap) {
            bound = state.bitmap
            canvas = Canvas(bound)
            canvas.scale(state.scale, state.scale)
            stack.clear()
            ds = DrawState()
            path.reset()
            hasCur = false
        }
        return canvas
    }

    private fun def(name: String, f: (List<Any?>) -> Any?) {
        fns[name] = nf(name) { _, a -> f(a) }
    }

    private fun n(a: List<Any?>, i: Int): Float = toNum(a.arg(i)).toFloat()

    private fun ok(vararg v: Float): Boolean = v.all { !it.isNaN() && !it.isInfinite() }

    private fun colorOf(v: Any?): Int? = parseColorValue(toStr(v))?.toArgb()

    private fun paintFor(fill: Boolean): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = if (fill) Paint.Style.FILL else Paint.Style.STROKE
        val src = if (fill) ds.fill else ds.stroke
        if (src is CwGradient) {
            p.shader = src.shader()
            p.alpha = (255f * ds.alpha).toInt().coerceIn(0, 255)
        } else {
            val c = parseColorValue(toStr(src)) ?: Color.Black
            p.color = c.toArgb()
            p.alpha = (255f * c.alpha * ds.alpha).toInt().coerceIn(0, 255)
        }
        if (!fill) {
            p.strokeWidth = ds.lineWidth
            p.strokeCap = ds.cap
            p.strokeJoin = ds.join
            p.strokeMiter = ds.miter
            val dash = ds.dash
            if (dash != null && dash.isNotEmpty()) p.pathEffect = DashPathEffect(dash, ds.dashOffset)
        }
        if (ds.shadowBlur > 0f || ds.shadowX != 0f || ds.shadowY != 0f) {
            if (Color(ds.shadowColor).alpha > 0f) {
                p.setShadowLayer(ds.shadowBlur * state.scale / 2f, ds.shadowX * state.scale, ds.shadowY * state.scale, ds.shadowColor)
            }
        }
        val mode = when (ds.composite) {
            "lighter" -> PorterDuff.Mode.ADD
            "destination-out" -> PorterDuff.Mode.DST_OUT
            "destination-over" -> PorterDuff.Mode.DST_OVER
            "source-atop" -> PorterDuff.Mode.SRC_ATOP
            "multiply" -> PorterDuff.Mode.MULTIPLY
            "screen" -> PorterDuff.Mode.SCREEN
            "xor" -> PorterDuff.Mode.XOR
            "copy" -> PorterDuff.Mode.SRC
            else -> null
        }
        if (mode != null) p.xfermode = PorterDuffXfermode(mode)
        return p
    }

    private fun textPaint(fill: Boolean): Paint {
        val p = paintFor(fill)
        p.typeface = ds.typeface
        p.textSize = ds.fontPx
        p.textAlign = when (ds.align) {
            "center" -> Paint.Align.CENTER
            "right", "end" -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }
        return p
    }

    private fun baselineY(p: Paint, y: Float): Float {
        val fm = p.fontMetrics
        return when (ds.baseline) {
            "top", "hanging" -> y - fm.ascent
            "middle" -> y - (fm.ascent + fm.descent) / 2f
            "bottom", "ideographic" -> y - fm.descent
            else -> y
        }
    }

    private fun parseFont(f: String) {
        var size = ds.fontPx
        var style = Typeface.NORMAL
        val fam = StringBuilder()
        var gotSize = false
        for (tok in splitSpaces(f)) {
            val t = tok.lowercase()
            if (!gotSize) {
                when {
                    t == "italic" || t == "oblique" -> {
                        style = style or Typeface.ITALIC
                        continue
                    }
                    t == "bold" || t == "bolder" || (t.toIntOrNull() != null && t.length == 3 && t.toInt() >= 600) -> {
                        style = style or Typeface.BOLD
                        continue
                    }
                    t == "normal" || t == "lighter" || (t.toIntOrNull() != null && t.length == 3) || t == "small-caps" -> continue
                }
                val sizeTok = t.substringBefore('/')
                val num = sizeTok.takeWhile { it.isDigit() || it == '.' }.toFloatOrNull()
                if (num != null && (sizeTok.endsWith("px") || sizeTok.endsWith("pt") || sizeTok.endsWith("em") || sizeTok.endsWith("rem"))) {
                    size = when {
                        sizeTok.endsWith("pt") -> num * 4f / 3f
                        sizeTok.endsWith("em") || sizeTok.endsWith("rem") -> num * 16f
                        else -> num
                    }
                    gotSize = true
                    continue
                }
            }
            if (gotSize) {
                if (fam.isNotEmpty()) fam.append(' ')
                fam.append(tok)
            }
        }
        if (!gotSize) return
        val famLower = fam.toString().lowercase()
        val base: Typeface = when {
            famLower.contains("cursive") || famLower.contains("script") || famLower.contains("handwriting") -> Typeface.create("cursive", Typeface.NORMAL)
            famLower.contains("mono") || famLower.contains("courier") || famLower.contains("consolas") -> Typeface.MONOSPACE
            famLower.contains("serif") && !famLower.contains("sans") -> Typeface.SERIF
            famLower.contains("times") || famLower.contains("georgia") -> Typeface.SERIF
            else -> Typeface.DEFAULT
        }
        ds.font = f
        ds.fontPx = size
        ds.typeface = Typeface.create(base, style)
    }

    private fun moveTo(x: Float, y: Float) {
        path.moveTo(x, y)
        curX = x
        curY = y
        startX = x
        startY = y
        hasCur = true
    }

    private fun lineTo(x: Float, y: Float) {
        if (!hasCur) {
            moveTo(x, y)
            return
        }
        path.lineTo(x, y)
        curX = x
        curY = y
    }

    private fun arc(x: Float, y: Float, r: Float, sa: Float, ea: Float, ccw: Boolean) {
        val twoPi = (Math.PI * 2.0).toFloat()
        var sweep = ea - sa
        if (!ccw) {
            if (sweep >= twoPi) sweep = twoPi else while (sweep < 0f) sweep += twoPi
        } else {
            if (sweep <= -twoPi) sweep = -twoPi else while (sweep > 0f) sweep -= twoPi
        }
        val rect = RectF(x - r, y - r, x + r, y + r)
        val sx = x + r * Math.cos(sa.toDouble()).toFloat()
        val sy = y + r * Math.sin(sa.toDouble()).toFloat()
        if (!hasCur) moveTo(sx, sy) else lineTo(sx, sy)
        val startDeg = Math.toDegrees(sa.toDouble()).toFloat()
        val sweepDeg = Math.toDegrees(sweep.toDouble()).toFloat()
        if (Math.abs(sweepDeg) >= 359.9f) {
            // 安卓画整圆时，一次转满 360 度会被当成 0 度、什么都画不出来，所以拆成两个半圆
            val half = if (sweepDeg < 0f) -180f else 180f
            path.arcTo(rect, startDeg, half, false)
            path.arcTo(rect, startDeg + half, half, false)
        } else {
            path.arcTo(rect, startDeg, sweepDeg, false)
        }
        val ea2 = sa + sweep
        curX = x + r * Math.cos(ea2.toDouble()).toFloat()
        curY = y + r * Math.sin(ea2.toDouble()).toFloat()
    }

    private fun arcTo(x1: Float, y1: Float, x2: Float, y2: Float, r: Float) {
        if (!hasCur) moveTo(x1, y1)
        val v0x = curX - x1
        val v0y = curY - y1
        val v2x = x2 - x1
        val v2y = y2 - y1
        val l0 = Math.sqrt((v0x * v0x + v0y * v0y).toDouble()).toFloat()
        val l2 = Math.sqrt((v2x * v2x + v2y * v2y).toDouble()).toFloat()
        val cross = v0x * v2y - v0y * v2x
        if (r <= 0f || l0 == 0f || l2 == 0f || Math.abs(cross) < 1e-6f) {
            lineTo(x1, y1)
            return
        }
        val dot = v0x * v2x + v0y * v2y
        val angle = Math.atan2(Math.abs(cross).toDouble(), dot.toDouble()).toFloat()
        val t = (r / Math.tan((angle / 2f).toDouble())).toFloat()
        val u0x = v0x / l0
        val u0y = v0y / l0
        val u2x = v2x / l2
        val u2y = v2y / l2
        val t1x = x1 + u0x * t
        val t1y = y1 + u0y * t
        val t2x = x1 + u2x * t
        val t2y = y1 + u2y * t
        var bx = u0x + u2x
        var by = u0y + u2y
        val bl = Math.sqrt((bx * bx + by * by).toDouble()).toFloat()
        bx /= bl
        by /= bl
        val dist = (r / Math.sin((angle / 2f).toDouble())).toFloat()
        val cx = x1 + bx * dist
        val cy = y1 + by * dist
        val a = Math.atan2((t1y - cy).toDouble(), (t1x - cx).toDouble()).toFloat()
        val b = Math.atan2((t2y - cy).toDouble(), (t2x - cx).toDouble()).toFloat()
        var sweep = b - a
        val pi = Math.PI.toFloat()
        while (sweep > pi) sweep -= 2f * pi
        while (sweep < -pi) sweep += 2f * pi
        lineTo(t1x, t1y)
        path.arcTo(RectF(cx - r, cy - r, cx + r, cy + r), Math.toDegrees(a.toDouble()).toFloat(), Math.toDegrees(sweep.toDouble()).toFloat(), false)
        curX = t2x
        curY = t2y
    }

    private fun applyMatrix(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float, replace: Boolean) {
        val m = Matrix()
        m.setValues(floatArrayOf(a, c, e, b, d, f, 0f, 0f, 1f))
        val cnv = cv()
        if (replace) {
            val base = Matrix()
            base.setScale(state.scale, state.scale)
            base.preConcat(m)
            cnv.setMatrix(base)
        } else {
            cnv.concat(m)
        }
    }

    private fun buildFns() {
        def("save") { _ ->
            cv().save()
            stack.add(ds.copy())
            Undefined
        }
        def("restore") { _ ->
            if (stack.isNotEmpty()) {
                cv().restore()
                ds = stack.removeAt(stack.size - 1)
            }
            Undefined
        }
        def("beginPath") { _ ->
            path.reset()
            hasCur = false
            Undefined
        }
        def("closePath") { _ ->
            if (hasCur) {
                path.close()
                curX = startX
                curY = startY
            }
            Undefined
        }
        def("moveTo") { a ->
            if (ok(n(a, 0), n(a, 1))) moveTo(n(a, 0), n(a, 1))
            Undefined
        }
        def("lineTo") { a ->
            if (ok(n(a, 0), n(a, 1))) lineTo(n(a, 0), n(a, 1))
            Undefined
        }
        def("quadraticCurveTo") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3))) {
                if (!hasCur) moveTo(n(a, 0), n(a, 1))
                path.quadTo(n(a, 0), n(a, 1), n(a, 2), n(a, 3))
                curX = n(a, 2)
                curY = n(a, 3)
            }
            Undefined
        }
        def("bezierCurveTo") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), n(a, 5))) {
                if (!hasCur) moveTo(n(a, 0), n(a, 1))
                path.cubicTo(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), n(a, 5))
                curX = n(a, 4)
                curY = n(a, 5)
            }
            Undefined
        }
        def("arc") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4)) && n(a, 2) >= 0f) arc(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), truthy(a.arg(5)))
            Undefined
        }
        def("arcTo") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4))) arcTo(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4))
            Undefined
        }
        def("ellipse") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), n(a, 5), n(a, 6))) {
                val x = n(a, 0)
                val y = n(a, 1)
                val rx = n(a, 2)
                val ry = n(a, 3)
                val tmp = Path()
                val twoPi = (Math.PI * 2.0).toFloat()
                val sa = n(a, 5)
                val ea = n(a, 6)
                if (Math.abs(ea - sa) >= twoPi) {
                    tmp.addOval(RectF(x - rx, y - ry, x + rx, y + ry), Path.Direction.CW)
                } else {
                    tmp.arcTo(RectF(x - rx, y - ry, x + rx, y + ry), Math.toDegrees(sa.toDouble()).toFloat(), Math.toDegrees((ea - sa).toDouble()).toFloat(), true)
                }
                val rot = n(a, 4)
                if (rot != 0f) {
                    val m = Matrix()
                    m.setRotate(Math.toDegrees(rot.toDouble()).toFloat(), x, y)
                    tmp.transform(m)
                }
                path.addPath(tmp)
                hasCur = true
            }
            Undefined
        }
        def("rect") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3))) {
                path.addRect(n(a, 0), n(a, 1), n(a, 0) + n(a, 2), n(a, 1) + n(a, 3), Path.Direction.CW)
                moveTo(n(a, 0), n(a, 1))
            }
            Undefined
        }
        def("roundRect") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3))) {
                val rr = a.arg(4)
                // 圆角可以写一个数，也可以写数组：[左上, 右上, 右下, 左下]，写 2 个或 3 个时和网页的规则一致
                val rs: List<Float> = if (rr is JsArray) rr.list.map { toNum(it).toFloat() } else if (rr === Undefined) emptyList() else listOf(toNum(rr).toFloat())
                val r = FloatArray(4)
                when (rs.size) {
                    0 -> {}
                    1 -> for (i in 0..3) r[i] = rs[0]
                    2 -> {
                        r[0] = rs[0]
                        r[2] = rs[0]
                        r[1] = rs[1]
                        r[3] = rs[1]
                    }
                    3 -> {
                        r[0] = rs[0]
                        r[1] = rs[1]
                        r[3] = rs[1]
                        r[2] = rs[2]
                    }
                    else -> for (i in 0..3) r[i] = rs[i]
                }
                for (i in 0..3) if (r[i].isNaN() || r[i] < 0f) r[i] = 0f
                val radii = floatArrayOf(r[0], r[0], r[1], r[1], r[2], r[2], r[3], r[3])
                path.addRoundRect(RectF(n(a, 0), n(a, 1), n(a, 0) + n(a, 2), n(a, 1) + n(a, 3)), radii, Path.Direction.CW)
                moveTo(n(a, 0), n(a, 1))
            }
            Undefined
        }
        def("fill") { _ ->
            cv().drawPath(path, paintFor(true))
            Undefined
        }
        def("stroke") { _ ->
            cv().drawPath(path, paintFor(false))
            Undefined
        }
        def("clip") { _ ->
            cv().clipPath(path)
            Undefined
        }
        def("fillRect") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3))) cv().drawRect(n(a, 0), n(a, 1), n(a, 0) + n(a, 2), n(a, 1) + n(a, 3), paintFor(true))
            Undefined
        }
        def("strokeRect") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3))) cv().drawRect(n(a, 0), n(a, 1), n(a, 0) + n(a, 2), n(a, 1) + n(a, 3), paintFor(false))
            Undefined
        }
        def("clearRect") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3))) {
                val p = Paint()
                p.style = Paint.Style.FILL
                p.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                cv().drawRect(n(a, 0), n(a, 1), n(a, 0) + n(a, 2), n(a, 1) + n(a, 3), p)
            }
            Undefined
        }
        def("fillText") { a ->
            if (ok(n(a, 1), n(a, 2))) {
                val p = textPaint(true)
                cv().drawText(toStr(a.arg(0)), n(a, 1), baselineY(p, n(a, 2)), p)
            }
            Undefined
        }
        def("strokeText") { a ->
            if (ok(n(a, 1), n(a, 2))) {
                val p = textPaint(false)
                cv().drawText(toStr(a.arg(0)), n(a, 1), baselineY(p, n(a, 2)), p)
            }
            Undefined
        }
        def("measureText") { a ->
            val p = textPaint(true)
            val o = JsObject()
            o.props["width"] = p.measureText(toStr(a.arg(0))).toDouble()
            o
        }
        def("translate") { a ->
            if (ok(n(a, 0), n(a, 1))) cv().translate(n(a, 0), n(a, 1))
            Undefined
        }
        def("rotate") { a ->
            if (ok(n(a, 0))) cv().rotate(Math.toDegrees(n(a, 0).toDouble()).toFloat())
            Undefined
        }
        def("scale") { a ->
            if (ok(n(a, 0), n(a, 1))) cv().scale(n(a, 0), n(a, 1))
            Undefined
        }
        def("transform") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), n(a, 5))) applyMatrix(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), n(a, 5), false)
            Undefined
        }
        def("setTransform") { a ->
            if (ok(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), n(a, 5))) applyMatrix(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), n(a, 5), true)
            Undefined
        }
        def("resetTransform") { _ ->
            applyMatrix(1f, 0f, 0f, 1f, 0f, 0f, true)
            Undefined
        }
        def("setLineDash") { a ->
            val arr = a.arg(0)
            if (arr is JsArray && arr.list.isNotEmpty()) {
                val vals = arr.list.map { toNum(it).toFloat() }
                val full = if (vals.size % 2 == 1) vals + vals else vals
                ds.dash = if (full.all { it >= 0f && !it.isNaN() } && full.any { it > 0f }) full.toFloatArray() else null
            } else {
                ds.dash = null
            }
            Undefined
        }
        def("createLinearGradient") { a -> CwGradient(0, floatArrayOf(n(a, 0), n(a, 1), n(a, 2), n(a, 3), 0f, 0f)) }
        def("createRadialGradient") { a -> CwGradient(1, floatArrayOf(n(a, 0), n(a, 1), n(a, 2), n(a, 3), n(a, 4), n(a, 5))) }
        def("createConicGradient") { a -> CwGradient(2, floatArrayOf(n(a, 0), n(a, 1), n(a, 2), 0f, 0f, 0f)) }
        def("drawImage") { _ -> Undefined }
    }

    override fun getProp(name: String): Any? {
        val f = fns[name]
        if (f != null) return f
        return when (name) {
            "fillStyle" -> ds.fill
            "strokeStyle" -> ds.stroke
            "lineWidth" -> ds.lineWidth.toDouble()
            "lineCap" -> when (ds.cap) {
                Paint.Cap.ROUND -> "round"
                Paint.Cap.SQUARE -> "square"
                else -> "butt"
            }
            "lineJoin" -> when (ds.join) {
                Paint.Join.ROUND -> "round"
                Paint.Join.BEVEL -> "bevel"
                else -> "miter"
            }
            "miterLimit" -> ds.miter.toDouble()
            "font" -> ds.font
            "textAlign" -> ds.align
            "textBaseline" -> ds.baseline
            "globalAlpha" -> ds.alpha.toDouble()
            "globalCompositeOperation" -> ds.composite
            "shadowBlur" -> ds.shadowBlur.toDouble()
            "shadowOffsetX" -> ds.shadowX.toDouble()
            "shadowOffsetY" -> ds.shadowY.toDouble()
            "lineDashOffset" -> ds.dashOffset.toDouble()
            "canvas" -> element
            else -> super.getProp(name)
        }
    }

    override fun hasProp(name: String): Boolean = fns.containsKey(name) || getProp(name) !== Undefined

    override fun setProp(name: String, value: Any?) {
        when (name) {
            "fillStyle" -> if (value is CwGradient || (value is String && colorOf(value) != null)) ds.fill = value
            "strokeStyle" -> if (value is CwGradient || (value is String && colorOf(value) != null)) ds.stroke = value
            "lineWidth" -> {
                val v = toNum(value).toFloat()
                if (v > 0f && !v.isInfinite()) ds.lineWidth = v
            }
            "lineCap" -> ds.cap = when (toStr(value)) {
                "round" -> Paint.Cap.ROUND
                "square" -> Paint.Cap.SQUARE
                else -> Paint.Cap.BUTT
            }
            "lineJoin" -> ds.join = when (toStr(value)) {
                "round" -> Paint.Join.ROUND
                "bevel" -> Paint.Join.BEVEL
                else -> Paint.Join.MITER
            }
            "miterLimit" -> {
                val v = toNum(value).toFloat()
                if (v > 0f) ds.miter = v
            }
            "font" -> parseFont(toStr(value))
            "textAlign" -> ds.align = toStr(value)
            "textBaseline" -> ds.baseline = toStr(value)
            "globalAlpha" -> {
                val v = toNum(value).toFloat()
                if (!v.isNaN() && v >= 0f && v <= 1f) ds.alpha = v
            }
            "globalCompositeOperation" -> ds.composite = toStr(value)
            "shadowBlur" -> {
                val v = toNum(value).toFloat()
                if (v >= 0f && !v.isInfinite()) ds.shadowBlur = v
            }
            "shadowColor" -> ds.shadowColor = colorOf(value) ?: 0
            "shadowOffsetX" -> {
                val v = toNum(value).toFloat()
                if (ok(v)) ds.shadowX = v
            }
            "shadowOffsetY" -> {
                val v = toNum(value).toFloat()
                if (ok(v)) ds.shadowY = v
            }
            "lineDashOffset" -> {
                val v = toNum(value).toFloat()
                if (ok(v)) ds.dashOffset = v
            }
            else -> super.setProp(name, value)
        }
    }

    override fun jsString(): String = "[object CanvasRenderingContext2D]"
}
