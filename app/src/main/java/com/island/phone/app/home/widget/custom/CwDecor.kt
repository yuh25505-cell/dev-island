package com.island.phone.app.home.widget.custom

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawOutline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

// 一个元素的“外观”：背景、边框、圆角、阴影、裁剪
internal class Decor(
    val bg: Color?,
    val grads: List<Gradient>,
    val bgUrl: String?,
    val bgSize: String?,
    val bgPos: String?,
    val bgRepeat: String,
    val radii: List<Len>,
    val bw: FloatArray,
    val bColors: List<Color>,
    val bStyles: List<String>,
    val shadows: List<BoxShadow>,
    val clipPath: String?,
    val ctx: LenCtx,
) {
    val hasBorder: Boolean get() = bw.any { it > 0f }
}

private fun radiusPx(l: Len, basis: Float, d: Float): Float = l.px * d + l.pct * basis / 100f

private fun roundedOutline(radii: List<Len>, size: Size, d: Float): Outline {
    val w = size.width
    val h = size.height
    var tlx = radiusPx(radii[0], w, d)
    var tly = radiusPx(radii[0], h, d)
    var trx = radiusPx(radii[1], w, d)
    var try2 = radiusPx(radii[1], h, d)
    var brx = radiusPx(radii[2], w, d)
    var bry = radiusPx(radii[2], h, d)
    var blx = radiusPx(radii[3], w, d)
    var bly = radiusPx(radii[3], h, d)
    if (tlx <= 0f && tly <= 0f && trx <= 0f && try2 <= 0f && brx <= 0f && bry <= 0f && blx <= 0f && bly <= 0f) {
        return Outline.Rectangle(Rect(0f, 0f, w, h))
    }
    var f = 1f
    if (tlx + trx > w && tlx + trx > 0f) f = minOf(f, w / (tlx + trx))
    if (blx + brx > w && blx + brx > 0f) f = minOf(f, w / (blx + brx))
    if (tly + bly > h && tly + bly > 0f) f = minOf(f, h / (tly + bly))
    if (try2 + bry > h && try2 + bry > 0f) f = minOf(f, h / (try2 + bry))
    if (f < 1f) {
        tlx *= f
        tly *= f
        trx *= f
        try2 *= f
        brx *= f
        bry *= f
        blx *= f
        bly *= f
    }
    return Outline.Rounded(
        RoundRect(
            0f, 0f, w, h,
            CornerRadius(maxOf(0f, tlx), maxOf(0f, tly)),
            CornerRadius(maxOf(0f, trx), maxOf(0f, try2)),
            CornerRadius(maxOf(0f, brx), maxOf(0f, bry)),
            CornerRadius(maxOf(0f, blx), maxOf(0f, bly)),
        ),
    )
}

private fun clipOutline(spec: String, size: Size, d: Float, ctx: LenCtx): Outline? {
    val s = spec.trim()
    val open = s.indexOf('(')
    if (open < 0 || !s.endsWith(")")) return null
    val name = s.substring(0, open).trim().lowercase()
    val inner = s.substring(open + 1, s.length - 1).trim()
    val w = size.width
    val h = size.height
    fun px(tok: String, basis: Float): Float? {
        val l = parseLen(tok, ctx) ?: return null
        return l.px * d + l.pct * basis / 100f
    }
    fun posOf(tok: String, basis: Float): Float? = when (tok.lowercase()) {
        "left", "top" -> 0f
        "center" -> basis / 2f
        "right", "bottom" -> basis
        else -> px(tok, basis)
    }
    when (name) {
        "circle", "ellipse" -> {
            val parts = inner.split(Regex("\\bat\\b"), 2)
            val shapeToks = splitSpaces(parts[0].trim())
            val posToks = splitSpaces(parts.getOrNull(1)?.trim() ?: "center")
            val cx = posOf(posToks.getOrNull(0) ?: "center", w) ?: (w / 2f)
            val cy = posOf(posToks.getOrNull(1) ?: "center", h) ?: (h / 2f)
            val path = Path()
            if (name == "circle") {
                val ref = Math.sqrt(((w * w + h * h) / 2f).toDouble()).toFloat()
                val r = shapeToks.getOrNull(0)?.let { if (it.lowercase() == "closest-side") minOf(w, h) / 2f else px(it, ref) } ?: (minOf(w, h) / 2f)
                path.addOval(Rect(cx - r, cy - r, cx + r, cy + r))
            } else {
                val rx = shapeToks.getOrNull(0)?.let { px(it, w) } ?: (w / 2f)
                val ry = shapeToks.getOrNull(1)?.let { px(it, h) } ?: (h / 2f)
                path.addOval(Rect(cx - rx, cy - ry, cx + rx, cy + ry))
            }
            return Outline.Generic(path)
        }
        "inset" -> {
            val parts = inner.split(Regex("\\bround\\b"), 2)
            val toks = splitSpaces(parts[0].trim())
            if (toks.isEmpty() || toks.size > 4) return null
            val t = toks[0]
            val r = toks.getOrElse(1) { t }
            val b = toks.getOrElse(2) { t }
            val l = toks.getOrElse(3) { r }
            val top = px(t, h) ?: 0f
            val right = px(r, w) ?: 0f
            val bottom = px(b, h) ?: 0f
            val left = px(l, w) ?: 0f
            if (w - left - right <= 0f || h - top - bottom <= 0f) return null
            val rad = parts.getOrNull(1)?.trim()?.let { splitSpaces(it).firstOrNull() }?.let { px(it, w) } ?: 0f
            return Outline.Rounded(RoundRect(left, top, w - right, h - bottom, CornerRadius(rad, rad)))
        }
        "polygon" -> {
            val pts = splitTopLevel(inner, ',').map { it.trim() }.filter { it.isNotEmpty() }
            val path = Path()
            var first = true
            for (p in pts) {
                val t = splitSpaces(p)
                if (t.size < 2) continue
                val x = px(t[0], w) ?: continue
                val y = px(t[1], h) ?: continue
                if (first) {
                    path.moveTo(x, y)
                    first = false
                } else {
                    path.lineTo(x, y)
                }
            }
            if (first) return null
            path.close()
            return Outline.Generic(path)
        }
    }
    return null
}

internal fun cssOutline(radii: List<Len>, clip: String?, ctx: LenCtx, size: Size, d: Float): Outline {
    if (clip != null && clip.trim().lowercase() != "none") {
        val o = clipOutline(clip, size, d, ctx)
        if (o != null) return o
    }
    return roundedOutline(radii, size, d)
}

internal class CssShape(
    private val radii: List<Len>,
    private val clip: String?,
    private val ctx: LenCtx,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        cssOutline(radii, clip, ctx, size, density.density)
}

internal fun outlinePath(o: Outline): Path = when (o) {
    is Outline.Rectangle -> Path().apply { addRect(o.rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(o.roundRect) }
    is Outline.Generic -> o.path
}

private fun baseRound(o: Outline): RoundRect = when (o) {
    is Outline.Rounded -> o.roundRect
    is Outline.Rectangle -> RoundRect(o.rect, CornerRadius.Zero)
    is Outline.Generic -> RoundRect(o.bounds, CornerRadius.Zero)
}

private fun grown(rr: RoundRect, g: Float, dx: Float, dy: Float): RoundRect {
    val l = rr.left - g + dx
    val t = rr.top - g + dy
    val r = maxOf(l, rr.right + g + dx)
    val b = maxOf(t, rr.bottom + g + dy)
    fun cr(c: CornerRadius) = CornerRadius(maxOf(0f, c.x + g), maxOf(0f, c.y + g))
    return RoundRect(l, t, r, b, cr(rr.topLeftCornerRadius), cr(rr.topRightCornerRadius), cr(rr.bottomRightCornerRadius), cr(rr.bottomLeftCornerRadius))
}

internal fun DrawScope.drawShadows(shadows: List<BoxShadow>, outline: Outline, d: Float) {
    if (shadows.isEmpty()) return
    val base = baseRound(outline)
    val boxPath = outlinePath(outline)
    for (sh in shadows.reversed()) {
        if (sh.inset) continue
        val blur = sh.blur * d
        val steps = if (blur <= 0.5f) 1 else minOf(10, Math.ceil((blur / 2f).toDouble()).toInt() + 1)
        val alpha = minOf(1f, sh.color.alpha / steps * (if (steps == 1) 1f else 1.15f))
        clipPath(boxPath, ClipOp.Difference) {
            for (k in steps downTo 1) {
                val frac = if (steps == 1) 0f else (k - 1f) / (steps - 1f)
                val g = sh.spread * d + blur * frac * 0.9f
                val p = Path().apply { addRoundRect(grown(base, g, sh.dx * d, sh.dy * d)) }
                drawPath(p, sh.color.copy(alpha = alpha))
            }
        }
    }
}

private fun posFrac(tok: String, free: Float, d: Float): Float {
    val t = tok.lowercase()
    return when (t) {
        "left", "top" -> 0f
        "center" -> free / 2f
        "right", "bottom" -> free
        else -> {
            if (t.endsWith("%")) (t.removeSuffix("%").toFloatOrNull() ?: 0f) / 100f * free
            else (t.removeSuffix("px").toFloatOrNull() ?: 0f) * d
        }
    }
}

private fun DrawScope.drawBgImage(decor: Decor, outline: Outline, bmp: ImageBitmap, d: Float) {
    val w = size.width
    val h = size.height
    val bw = bmp.width.toFloat()
    val bh = bmp.height.toFloat()
    if (bw <= 0f || bh <= 0f || w <= 0f || h <= 0f) return
    var dw = bw
    var dh = bh
    val sz = decor.bgSize?.trim()?.lowercase()
    if (sz == "cover") {
        val s = maxOf(w / bw, h / bh)
        dw = bw * s
        dh = bh * s
    } else if (sz == "contain") {
        val s = minOf(w / bw, h / bh)
        dw = bw * s
        dh = bh * s
    } else if (sz != null && sz != "auto") {
        val toks = splitSpaces(sz)
        val lw = parseLen(toks[0], decor.ctx)
        val lh = toks.getOrNull(1)?.let { parseLen(it, decor.ctx) }
        val pw = lw?.let { it.px * d + it.pct * w / 100f }
        val ph = lh?.let { it.px * d + it.pct * h / 100f }
        if (pw != null && ph != null) {
            dw = pw
            dh = ph
        } else if (pw != null) {
            dw = pw
            dh = bh * pw / bw
        } else if (ph != null) {
            dh = ph
            dw = bw * ph / bh
        }
    }
    if (dw < 1f || dh < 1f) return
    val posToks = splitSpaces(decor.bgPos ?: "0% 0%")
    val px0 = posFrac(posToks.getOrNull(0) ?: "0%", w - dw, d)
    val py0 = posFrac(posToks.getOrNull(1) ?: (posToks.getOrNull(0) ?: "0%").let { if (it.lowercase() == "center") "center" else "0%" }, h - dh, d)
    val rep = decor.bgRepeat
    val repX = rep == "repeat" || rep == "repeat-x" || rep == "space" || rep == "round"
    val repY = rep == "repeat" || rep == "repeat-y" || rep == "space" || rep == "round"
    var startX = px0
    var startY = py0
    if (repX) while (startX > 0f) startX -= dw
    if (repY) while (startY > 0f) startY -= dh
    clipPath(outlinePath(outline)) {
        var tiles = 0
        var y = startY
        while (y < h && tiles < 600) {
            var x = startX
            while (x < w && tiles < 600) {
                drawImage(
                    bmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(bmp.width, bmp.height),
                    dstOffset = IntOffset(Math.round(x), Math.round(y)),
                    dstSize = IntSize(Math.round(dw), Math.round(dh)),
                )
                tiles++
                if (!repX) break
                x += dw
            }
            if (!repY) break
            y += dh
        }
    }
}

internal fun DrawScope.drawBackground(decor: Decor, outline: Outline, bmp: ImageBitmap?, d: Float) {
    val bg = decor.bg
    if (bg != null && bg.alpha > 0f) drawOutline(outline, bg)
    if (bmp != null) drawBgImage(decor, outline, bmp, d)
    for (g in decor.grads.reversed()) {
        val b = g.brush(size.width, size.height) ?: continue
        drawOutline(outline, b)
    }
}

internal fun DrawScope.drawBorderBox(decor: Decor, outline: Outline, d: Float) {
    if (!decor.hasBorder) return
    val bt = decor.bw[0] * d
    val br = decor.bw[1] * d
    val bb = decor.bw[2] * d
    val bl = decor.bw[3] * d
    val w = size.width
    val h = size.height
    val uniform = bt == br && br == bb && bb == bl
    val visible = (0 until 4).filter { decor.bw[it] > 0f }
    val firstColor = decor.bColors[visible[0]]
    val sameColor = visible.all { decor.bColors[it] == firstColor }
    val style = decor.bStyles[visible[0]]
    if (uniform && (style == "dashed" || style == "dotted")) {
        val sw = bt
        val rr = baseRound(outline)
        val half = sw / 2f
        val inset = RoundRect(
            rr.left + half, rr.top + half, rr.right - half, rr.bottom - half,
            CornerRadius(maxOf(0f, rr.topLeftCornerRadius.x - half), maxOf(0f, rr.topLeftCornerRadius.y - half)),
            CornerRadius(maxOf(0f, rr.topRightCornerRadius.x - half), maxOf(0f, rr.topRightCornerRadius.y - half)),
            CornerRadius(maxOf(0f, rr.bottomRightCornerRadius.x - half), maxOf(0f, rr.bottomRightCornerRadius.y - half)),
            CornerRadius(maxOf(0f, rr.bottomLeftCornerRadius.x - half), maxOf(0f, rr.bottomLeftCornerRadius.y - half)),
        )
        val p = Path().apply { addRoundRect(inset) }
        val dash = if (style == "dashed") floatArrayOf(sw * 3f, sw * 2f) else floatArrayOf(sw * 0.1f, sw * 2f)
        drawPath(
            p, firstColor,
            style = Stroke(width = sw, cap = if (style == "dotted") StrokeCap.Round else StrokeCap.Butt, pathEffect = PathEffect.dashPathEffect(dash)),
        )
        return
    }
    if (!sameColor) {
        if (bt > 0f) drawRect(decor.bColors[0], Offset(0f, 0f), Size(w, bt))
        if (bb > 0f) drawRect(decor.bColors[2], Offset(0f, h - bb), Size(w, bb))
        if (bl > 0f) drawRect(decor.bColors[3], Offset(0f, bt), Size(bl, maxOf(0f, h - bt - bb)))
        if (br > 0f) drawRect(decor.bColors[1], Offset(w - br, bt), Size(br, maxOf(0f, h - bt - bb)))
        return
    }
    val rr = baseRound(outline)
    val il = bl
    val it2 = bt
    val ir = w - br
    val ib = h - bb
    if (ir <= il || ib <= it2) {
        drawOutline(outline, firstColor)
        return
    }
    val inner = RoundRect(
        il, it2, ir, ib,
        CornerRadius(maxOf(0f, rr.topLeftCornerRadius.x - bl), maxOf(0f, rr.topLeftCornerRadius.y - bt)),
        CornerRadius(maxOf(0f, rr.topRightCornerRadius.x - br), maxOf(0f, rr.topRightCornerRadius.y - bt)),
        CornerRadius(maxOf(0f, rr.bottomRightCornerRadius.x - br), maxOf(0f, rr.bottomRightCornerRadius.y - bb)),
        CornerRadius(maxOf(0f, rr.bottomLeftCornerRadius.x - bl), maxOf(0f, rr.bottomLeftCornerRadius.y - bb)),
    )
    val innerPath = Path().apply { addRoundRect(inner) }
    clipPath(innerPath, ClipOp.Difference) {
        drawOutline(outline, firstColor)
    }
}
