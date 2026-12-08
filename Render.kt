package com.jakob.cover

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class Txt(val title: String, val artist: String, val lyrics: List<String>)
class Opts(val mode: String, val bg: String, val rot: Float, val eq: List<Float>, val txt: Txt, val wm: Boolean = true)

object Render {
    fun randomEq(): List<Float> {
        val r = java.util.Random()
        return List(22) { if (r.nextFloat() < 0.25f) 0.12f else 0.2f + r.nextFloat() * 0.8f }
    }

    private fun face(weight: Int, italic: Boolean = false): Typeface = Typeface.create(Typeface.SANS_SERIF, weight, italic)
    private fun col(a: Float, c: IntArray): Int = Color.argb((a * 255f).roundToInt().coerceIn(0, 255), c[0], c[1], c[2])
    private fun mix(a: IntArray, b: IntArray, t: Float): IntArray = IntArray(3) { (a[it] + (b[it] - a[it]) * t).roundToInt() }
    private fun lum(a: IntArray): Float = (0.2126f * a[0] + 0.7152f * a[1] + 0.0722f * a[2]) / 255f
    private fun solid(c: IntArray): Int = Color.rgb(c[0], c[1], c[2])
    private val WHITE = intArrayOf(255, 255, 255)

    fun sizeFor(mode: String, w: Int): Pair<Int, Int> {
        if (mode == "story" || mode == "storydisc" || mode == "storycover") {
            val W = min(max(w / 0.8f, 1080f), 2160f).roundToInt()
            return Pair(W, (W * 16f / 9f).roundToInt())
        }
        if (mode == "card") {
            val H = min(max(w, 640), 2400)
            return Pair((H * 2.1f).roundToInt(), H)
        }
        val S = min(w, 3000)
        val D = (S * 0.96f).roundToInt()
        return if (mode == "sleeve") Pair((D / 2f + S).roundToInt(), S) else Pair(D, D)
    }

    fun render(bmp: Bitmap, o: Opts): Bitmap = when (o.mode) {
        "card" -> drawCard(bmp, o)
        "story" -> drawStory(bmp, o, true)
        "storycover" -> drawStory(bmp, o, true, true)
        "storydisc" -> drawStory(bmp, o, false)
        else -> drawVinyl(bmp, o)
    }

    /* ---------- watermark ---------- */
    private fun drawWatermark(c: Canvas, x: Float, baseY: Float, size: Float, color: Int, align: Paint.Align, shadow: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.typeface = face(700)
        p.textSize = size
        p.color = color
        if (shadow) p.setShadowLayer(size * 0.25f, 0f, size * 0.05f, Color.argb(150, 0, 0, 0))
        val tw = p.measureText("vynl")
        val r = size * 0.36f
        val gap = size * 0.28f
        val total = r * 2f + gap + tw
        val x0 = when (align) { Paint.Align.CENTER -> x - total / 2f; Paint.Align.RIGHT -> x - total; else -> x }
        val cy = baseY - size * 0.33f
        val ip = Paint(Paint.ANTI_ALIAS_FLAG)
        ip.color = color
        ip.style = Paint.Style.STROKE
        ip.strokeWidth = r * 0.62f
        if (shadow) ip.setShadowLayer(size * 0.25f, 0f, size * 0.05f, Color.argb(150, 0, 0, 0))
        c.drawCircle(x0 + r, cy, r * 0.69f, ip)
        p.textAlign = Paint.Align.LEFT
        c.drawText("vynl", x0 + r * 2f + gap, baseY, p)
    }

    /* ---------- text helpers ---------- */
    private fun textPaint(weight: Int, align: Paint.Align, color: Int, italic: Boolean = false): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.typeface = face(weight, italic)
        p.textAlign = align
        p.color = color
        return p
    }

    private fun wrapText(p: Paint, s: String, maxW: Float): List<String> {
        val lines = ArrayList<String>()
        var cur = ""
        for (word in s.split(Regex("\\s+"))) {
            if (word.isEmpty()) continue
            var w = word
            while (p.measureText(w) > maxW && w.length > 1) {
                var k = w.length
                while (k > 1 && p.measureText(w.substring(0, k)) > maxW) k--
                if (cur.isNotEmpty()) { lines.add(cur); cur = "" }
                lines.add(w.substring(0, k))
                w = w.substring(k)
            }
            val t = if (cur.isNotEmpty()) "$cur $w" else w
            if (p.measureText(t) <= maxW) cur = t else { lines.add(cur); cur = w }
        }
        if (cur.isNotEmpty()) lines.add(cur)
        return lines
    }

    /** Draws a wrapped block (font shrinks to fit). Returns the bottom edge. */
    private fun fitBlock(c: Canvas, s: String, weight: Int, size: Float, color: Int, align: Paint.Align,
                         px: Float, yTop0: Float, maxW: Float, maxH: Float, centerY: Float? = null): Float {
        if (s.isEmpty()) return yTop0
        val p = textPaint(weight, align, color)
        var f = size
        var lines: List<String>
        while (true) {
            p.textSize = f
            lines = wrapText(p, s, maxW)
            if (lines.size * f * 1.2f <= maxH || f <= size * 0.4f) break
            f *= 0.94f
        }
        var yTop = yTop0
        if (centerY != null) yTop = centerY - lines.size * f * 1.2f / 2f
        val asc = p.fontMetrics.ascent
        lines.forEachIndexed { i, l -> c.drawText(l, px, yTop + i * f * 1.2f - asc, p) }
        return yTop + lines.size * f * 1.2f
    }

    private fun measureBlock(s: String, weight: Int, size: Float, maxW: Float, maxH: Float): Float {
        if (s.isEmpty()) return 0f
        val p = textPaint(weight, Paint.Align.CENTER, Color.WHITE)
        var f = size
        var n: Int
        while (true) {
            p.textSize = f
            n = wrapText(p, s, maxW).size
            if (n * f * 1.2f <= maxH || f <= size * 0.4f) break
            f *= 0.94f
        }
        return n * f * 1.2f
    }

    private fun measureLyrics(lines: List<String>, maxW: Float, size: Float): Float {
        val p = textPaint(500, Paint.Align.CENTER, Color.WHITE, true)
        p.textSize = size
        return lines.flatMap { wrapText(p, it, maxW) }.size * size * 1.3f
    }

    private fun drawLyrics(c: Canvas, lines: List<String>, px: Float, yTop: Float, maxW: Float, maxH: Float,
                           align: Paint.Align, size: Float, color: Int) {
        if (lines.isEmpty() || maxH < size * 1.3f) return
        val p = textPaint(500, align, color, true)
        var f = size
        var rows: List<String>
        while (true) {
            p.textSize = f
            rows = lines.flatMap { wrapText(p, it, maxW) }
            if (rows.size * f * 1.3f <= maxH || f <= size * 0.45f) break
            f *= 0.94f
        }
        val keep = max(1, floor(maxH / (f * 1.3f)).toInt())
        val asc = p.fontMetrics.ascent
        rows.take(keep).forEachIndexed { i, r -> c.drawText(r, px, yTop + i * f * 1.3f - asc, p) }
    }

    /* ---------- disc ---------- */
    private fun drawDisc(c: Canvas, bmp: Bitmap, cx: Float, cy: Float, R: Float, txt: Txt, rot: Float) {
        val D = R * 2f
        val u = D / 1000f
        val layer = c.save()
        val clipP = Path()
        clipP.addCircle(cx, cy, R, Path.Direction.CW)
        c.clipPath(clipP)
        c.save()
        c.translate(cx, cy)
        c.rotate(rot)
        c.drawBitmap(bmp, null, RectF(-R, -R, R, R), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        c.restore()

        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(cx, cy, R,
            intArrayOf(Color.argb(13, 0, 0, 0), Color.argb(13, 0, 0, 0), Color.argb(77, 0, 0, 0)),
            floatArrayOf(0f, 0.1f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(cx - R, cy - R, cx + R, cy + R, p)
        p.shader = null

        // grooves
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1f, R * 0.003f)
        var k = 0
        var r = R * 0.23f
        while (r < R * 0.995f) {
            p.color = if (k % 2 == 0) Color.argb(15, 255, 255, 255) else Color.argb(23, 0, 0, 0)
            c.drawCircle(cx, cy, r, p)
            r += R * 0.07f
            k++
        }

        // edge text
        val unit = listOf(txt.title, txt.artist).filter { it.isNotEmpty() }.joinToString("   •   ") { it.uppercase() } + "   •   "
        if (unit.trim().length > 1) {
            val fs = R * 0.058f
            val tp = textPaint(600, Paint.Align.CENTER, Color.argb(128, 255, 255, 255))
            tp.textSize = fs
            val tr = R * 0.937f
            val circ = (2.0 * PI * tr).toFloat()
            val chars = ArrayList<String>()
            var idx = 0
            while (idx < unit.length) {
                val cp = unit.codePointAt(idx)
                chars.add(String(Character.toChars(cp)))
                idx += Character.charCount(cp)
            }
            val base = chars.map { tp.measureText(it) }
            val unitW = base.sum()
            val n = max(1, (circ / (unitW + fs * 0.2f * chars.size)).roundToInt())
            val gap = (circ / n - unitW) / chars.size
            val fm = tp.fontMetrics
            val yOff = -(fm.ascent + fm.descent) / 2f
            var pos = 0f
            for (i in 0 until n) {
                chars.forEachIndexed { j, ch ->
                    val w = base[j] + gap
                    val ang = (-PI / 2.0 + Math.toRadians(rot.toDouble()) + ((pos + w / 2f) / tr).toDouble())
                    c.save()
                    c.translate(cx, cy)
                    c.rotate(Math.toDegrees(ang + PI / 2.0).toFloat())
                    c.translate(0f, -tr)
                    c.drawText(ch, 0f, yOff, tp)
                    c.restore()
                    pos += w
                }
            }
        }

        // sheen, label ring
        val sp = Paint(Paint.ANTI_ALIAS_FLAG)
        sp.shader = LinearGradient(cx - R, cy - R, cx + R, cy + R,
            intArrayOf(Color.argb(0, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(26, 255, 255, 255),
                Color.argb(0, 255, 255, 255), Color.argb(0, 255, 255, 255)),
            floatArrayOf(0f, 0.35f, 0.5f, 0.65f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(cx - R, cy - R, cx + R, cy + R, sp)
        val lp = Paint(Paint.ANTI_ALIAS_FLAG)
        lp.style = Paint.Style.STROKE
        lp.color = Color.argb(56, 255, 255, 255)
        lp.strokeWidth = u * 3f
        c.drawCircle(cx, cy, R * 0.2f, lp)

        // round mask
        c.restoreToCount(layer)

        val op = Paint(Paint.ANTI_ALIAS_FLAG)
        op.style = Paint.Style.STROKE
        op.color = Color.argb(115, 0, 0, 0)
        op.strokeWidth = u * 3f
        c.drawCircle(cx, cy, R - u * 1.5f, op)

        val hp = Paint(Paint.ANTI_ALIAS_FLAG)
        hp.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        c.drawCircle(cx, cy, R * 0.035f, hp)
    }

    private fun drawCover(c: Canvas, bmp: Bitmap, x0: Float, y0: Float, S: Float, shadowColor: Int?, blur: Float, dx: Float, dy: Float) {
        if (shadowColor != null) {
            val p = Paint()
            p.color = Color.BLACK
            p.setShadowLayer(blur * 0.9f, dx, dy, shadowColor)
            c.drawRect(x0, y0, x0 + S, y0 + S, p)
        }
        c.drawBitmap(bmp, null, RectF(x0, y0, x0 + S, y0 + S), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun drawVinyl(bmp: Bitmap, o: Opts): Bitmap {
        val S = min(bmp.width, 3000)
        val D = (S * 0.96f).roundToInt()
        val sleeve = o.mode == "sleeve"
        val (W, H) = sizeFor(o.mode, bmp.width)
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val u = D / 1000f
        drawDisc(c, bmp, D / 2f, H / 2f, D / 2f, o.txt, o.rot)
        if (sleeve) drawCover(c, bmp, D / 2f, 0f, S.toFloat(), Color.argb(128, 0, 0, 0), u * 30f, -u * 6f, 0f)
        return out
    }

    /* ---------- colours ---------- */
    private class Bin { var w = 0.0; var r = 0.0; var g = 0.0; var b = 0.0 }

    fun coverColors(bmp: Bitmap): Pair<IntArray, IntArray> {
        val n = 40
        val sm = Bitmap.createScaledBitmap(bmp, n, n, true)
        val px = IntArray(n * n)
        sm.getPixels(px, 0, n, 0, 0, n, n)
        val bins = HashMap<String, Bin>()
        for (p in px) {
            val r = Color.red(p); val g = Color.green(p); val b = Color.blue(p)
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            val sat = if (mx > 0) (mx - mn).toDouble() / mx else 0.0
            val v = mx / 255.0
            val key: String
            if (sat > 0.2 && v > 0.2) {
                val d = (mx - mn).toDouble()
                val h = if (mx == r) (((g - b) / d) + 6.0) % 6.0 else if (mx == g) (b - r) / d + 2.0 else (r - g) / d + 4.0
                key = "h" + floor(h * 2.0).toInt()
            } else {
                key = "g" + min(2, floor(v * 3.0).toInt())
            }
            val w = 0.05 + sat * sat
            val o = bins.getOrPut(key) { Bin() }
            o.w += w; o.r += r * w; o.g += g * w; o.b += b * w
        }
        val list = bins.values.sortedByDescending { it.w }.map {
            intArrayOf((it.r / it.w).roundToInt(), (it.g / it.w).roundToInt(), (it.b / it.w).roundToInt())
        }
        val c1 = list[0]
        fun dist(p: IntArray, q: IntArray) = hypot(hypot((p[0] - q[0]).toDouble(), (p[1] - q[1]).toDouble()), (p[2] - q[2]).toDouble())
        val c2 = list.drop(1).firstOrNull { dist(it, c1) > 70 } ?: mix(c1, WHITE, 0.22f)
        return Pair(c1, c2)
    }

    fun bgPair(bmp: Bitmap, bg: String): Pair<IntArray, IntArray> {
        val (c1, c2) = coverColors(bmp)
        return when (bg) {
            "solid" -> Pair(c1, c1)
            "white" -> Pair(c1, WHITE)
            "black" -> Pair(c1, intArrayOf(0, 0, 0))
            else -> Pair(c1, c2)
        }
    }

    /* ---------- card ---------- */
    private fun drawCard(bmp: Bitmap, o: Opts): Bitmap {
        val (W, H) = sizeFor("card", bmp.width)
        val txt = o.txt
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val Wf = W.toFloat(); val Hf = H.toFloat()
        val coverX = Wf - Hf
        val layer = c.save()
        val cardClip = Path()
        cardClip.addRoundRect(RectF(0f, 0f, Wf, Hf), Hf * 0.06f, Hf * 0.06f, Path.Direction.CW)
        c.clipPath(cardClip)

        val (c1, c2) = bgPair(bmp, o.bg)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG)
        bp.shader = LinearGradient(0f, 0f, Wf * 0.4f, Hf, solid(c1), solid(c2), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, Wf, Hf, bp)
        fun inkAt(t: Float): IntArray = if (lum(mix(c1, c2, t)) > 0.34f) intArrayOf(26, 26, 26) else intArrayOf(255, 255, 255)

        val R = Hf * 0.485f
        val cx = coverX - Hf * 0.39f + R
        val cy = Hf / 2f
        // grooves continue across the card
        val gs = R * 0.07f
        val gp = Paint(Paint.ANTI_ALIAS_FLAG)
        gp.style = Paint.Style.STROKE
        gp.strokeWidth = max(1f, R * 0.003f)
        var gk = 0
        var rr = R
        val lim = hypot(Wf, Hf) + cx
        while (rr < lim) {
            gp.color = if ((gk + 1) % 2 == 0) Color.argb(15, 255, 255, 255) else Color.argb(23, 0, 0, 0)
            c.drawCircle(cx, cy, rr, gp)
            rr += gs
            gk++
        }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG)
        sp.color = Color.BLACK
        sp.setShadowLayer(Hf * 0.035f * 0.9f, 0f, 0f, Color.argb(102, 0, 0, 0))
        c.drawCircle(cx, cy, R, sp)
        drawDisc(c, bmp, cx, cy, R, txt, o.rot)
        drawCover(c, bmp, coverX, 0f, Hf, Color.argb(89, 0, 0, 0), Hf * 0.045f, -Hf * 0.008f, 0f)

        // texts
        val tx = Hf * 0.065f
        val maxW = (cx - R) - tx - Hf * 0.03f
        val ink = inkAt(0.1f)
        val titleBottom = fitBlock(c, txt.title, 700, Hf * 0.095f, col(0.85f, ink), Paint.Align.LEFT, tx, Hf * 0.065f, maxW, Hf * 0.4f)
        val artistInk = col(0.88f, inkAt(0.5f))
        val artistMaxH = max(Hf * 0.07f, min(Hf * 0.25f, 2f * (Hf / 2f - titleBottom - Hf * 0.03f)))
        val artistBottom = max(fitBlock(c, txt.artist, 600, Hf * 0.055f, artistInk, Paint.Align.LEFT, tx, Hf * 0.55f, maxW, artistMaxH, Hf / 2f), Hf / 2f)
        if (txt.lyrics.isNotEmpty()) {
            val ly = artistBottom + Hf * 0.045f
            drawLyrics(c, txt.lyrics, tx, ly, maxW, Hf * 0.835f - ly, Paint.Align.LEFT, Hf * 0.042f, col(0.8f, inkAt(0.5f)))
        }

        // equalizer
        val bw = Hf * 0.016f
        val step = Hf * 0.0235f
        val base = Hf * 0.93f
        val maxH = Hf * 0.075f
        val minH = Hf * 0.012f
        val ep = Paint(Paint.ANTI_ALIAS_FLAG)
        ep.color = col(0.85f, inkAt(0.9f))
        o.eq.forEachIndexed { i, v ->
            val h = minH + (maxH - minH) * v
            c.drawRect(tx + i * step, base - h, tx + i * step + bw, base, ep)
        }

        if (o.wm) drawWatermark(c, Wf - Hf * 0.04f, Hf * 0.04f + Hf * 0.075f, Hf * 0.075f, Color.argb(215, 255, 255, 255), Paint.Align.RIGHT, true)
        // rounded corners
        c.restoreToCount(layer)
        return out
    }

    /* ---------- story (9:16) ---------- */
    private fun drawStory(bmp: Bitmap, o: Opts, withCover: Boolean, noDisc: Boolean = false): Bitmap {
        val (W, H) = sizeFor("story", bmp.width)
        val txt = o.txt
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val Wf = W.toFloat(); val Hf = H.toFloat()
        val hasLy = txt.lyrics.isNotEmpty()

        val (c1, c2) = bgPair(bmp, o.bg)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG)
        bp.shader = LinearGradient(0f, 0f, Wf * 0.3f, Hf, solid(c1), solid(c2), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, Wf, Hf, bp)
        fun inkAt(t: Float): IntArray = if (lum(mix(c1, c2, t)) > 0.34f) intArrayOf(26, 26, 26) else intArrayOf(255, 255, 255)
        val ink = inkAt(0.78f)

        val maxW = Wf * 0.84f
        val gapV = Wf * 0.06f
        val titleH = measureBlock(txt.title, 700, Wf * 0.07f, maxW, Wf * 0.17f)
        val artistH = measureBlock(txt.artist, 600, Wf * 0.042f, maxW, Wf * 0.1f)
        val textFixed = gapV + titleH + (if (txt.artist.isNotEmpty()) Wf * 0.02f + artistH else 0f)
        val bottomLimit = Hf - Wf * 0.16f
        val top = Wf * 0.12f
        val lyGap = if (hasLy) Wf * 0.045f else 0f
        val availAll = bottomLimit - top - textFixed - lyGap
        var lyH = 0f
        if (hasLy) lyH = min(measureLyrics(txt.lyrics, maxW, Wf * 0.04f), max(Wf * 0.1f, availAll - Wf * 0.55f))
        val vh = max(Wf * 0.3f, availAll - lyH)

        var S = 0f; var coverX = 0f; var coverY = 0f
        var R = 0f
        val cx = Wf / 2f
        var cy = 0f
        val visH: Float
        val vtop: Float
        if (noDisc) {
            S = min(Wf * 0.92f, vh) * 0.9f
            visH = S
            vtop = top + (vh - visH) * 0.5f
            coverX = (Wf - S) / 2f; coverY = vtop
        } else if (withCover) {
            S = min(Wf * 0.92f, vh / 1.39f) * 0.9f
            visH = S * 1.39f
            vtop = top + (vh - visH) * 0.5f
            coverX = (Wf - S) / 2f; coverY = vtop
            R = S * 0.485f
            cy = coverY + S * 0.905f
        } else {
            R = min(Wf * 0.47f, vh / 2f) * 0.9f
            visH = R * 2f
            vtop = top + (vh - visH) * 0.5f
            cy = vtop + R
        }
        val visBottom = vtop + visH

        if (!noDisc) {
            val gs = R * 0.07f
            val gp = Paint(Paint.ANTI_ALIAS_FLAG)
            gp.style = Paint.Style.STROKE
            gp.strokeWidth = max(1f, R * 0.003f)
            var gk = 0
            var rr = R
            val lim = hypot(Wf, Hf)
            while (rr < lim) {
                gp.color = if ((gk + 1) % 2 == 0) Color.argb(15, 255, 255, 255) else Color.argb(23, 0, 0, 0)
                c.drawCircle(cx, cy, rr, gp)
                rr += gs
                gk++
            }
            val sp = Paint(Paint.ANTI_ALIAS_FLAG)
            sp.color = Color.BLACK
            sp.setShadowLayer(Wf * 0.03f * 0.9f, 0f, 0f, Color.argb(102, 0, 0, 0))
            c.drawCircle(cx, cy, R, sp)
            drawDisc(c, bmp, cx, cy, R, txt, o.rot)
        }
        if (withCover) drawCover(c, bmp, coverX, coverY, S, Color.argb(82, 0, 0, 0), Wf * 0.05f, 0f, Wf * 0.012f)

        // text (centred), then equalizer
        var y = visBottom + gapV
        y = fitBlock(c, txt.title, 700, Wf * 0.07f, col(0.88f, ink), Paint.Align.CENTER, Wf / 2f, y, maxW, Wf * 0.17f)
        y = fitBlock(c, txt.artist, 600, Wf * 0.042f, col(0.88f, ink), Paint.Align.CENTER, Wf / 2f, y + Wf * 0.02f, maxW, Wf * 0.1f)
        if (hasLy) {
            val ly = y + lyGap
            val lyEnd = Hf - Wf * 0.165f
            drawLyrics(c, txt.lyrics, Wf / 2f, ly, maxW, lyEnd - ly, Paint.Align.CENTER, Wf * 0.04f, col(0.82f, ink))
        }

        val bw = Wf * 0.011f
        val step = Wf * 0.0165f
        val n = o.eq.size
        val total = (n - 1) * step + bw
        val base = Hf - Wf * 0.075f
        val maxH = Wf * 0.05f
        val minH = Wf * 0.008f
        val ep = Paint(Paint.ANTI_ALIAS_FLAG)
        ep.color = col(0.85f, inkAt(0.95f))
        o.eq.forEachIndexed { i, v ->
            val h = minH + (maxH - minH) * v
            val x0 = (Wf - total) / 2f + i * step
            c.drawRect(x0, base - h, x0 + bw, base, ep)
        }
        if (o.wm) drawWatermark(c, Wf - Wf * 0.05f, Wf * 0.085f, Wf * 0.055f, col(0.78f, inkAt(0.1f)), Paint.Align.RIGHT, false)
        return out
    }
}
