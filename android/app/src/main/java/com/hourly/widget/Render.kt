package com.hourly.widget

import android.content.Context
import android.graphics.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object Render {
    private const val BG = 0xF20F1115.toInt(); private const val CARD = 0xFF1C2029.toInt()
    private const val INK = 0xFFE8EAED.toInt(); private const val DIM = 0xFF9AA0A6.toInt()
    private const val MUTE = 0xFF5F6368.toInt(); private const val BLUE = 0xFF8AB4F8.toInt(); private const val SUN = 0xFFFBBC04.toInt()

    fun icon(c: Int, day: Boolean): String {
        val d = when {
            c == 0 -> "☀️"; c <= 2 -> "🌤️"; c == 3 -> "☁️"; c <= 48 -> "🌫️"; c <= 57 -> "🌦️"
            c <= 67 -> "🌧️"; c <= 77 -> "🌨️"; c <= 82 -> "🌧️"; c <= 86 -> "🌨️"; else -> "⛈️"
        }
        if (day) return d
        return when { c == 0 -> "🌙"; c <= 2 -> "☁️"; else -> d }
    }

    fun draw(ctx: Context, wDp: Int, hDp: Int, f: Forecast?): Bitmap {
        val d = ctx.resources.displayMetrics.density
        val W = (wDp * d).toInt().coerceIn(200, 1600); val H = (hDp * d).toInt().coerceIn(120, 1400)
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        fun p(size: Float, color: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size * d; this.color = color; textAlign = align
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        c.drawRoundRect(RectF(0f, 0f, W.toFloat(), H.toFloat()), 18 * d, 18 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BG })
        val pad = 10 * d; var y = pad
        val now = LocalDateTime.now()
        val base = y + 11 * d
        if (f == null) {
            c.drawText("Hourly", pad, base, p(12f, INK, true))
            c.drawText("Open the Hourly app to allow location", pad, base + 20 * d, p(11f, DIM)); return bmp
        }
        // Top-right: school ranges, today until 10:00 then tomorrow ("AM 19–24°  PM 12–19°")
        val day: LocalDate = if (now.hour < 10) now.toLocalDate() else now.toLocalDate().plusDays(1)
        val segs = mutableListOf<Pair<String, Paint>>()
        segs += (if (now.hour < 10) "today " else "tmrw ") to p(9f, MUTE)
        for ((lab, a, b) in listOf(Triple("AM ", 7, 12), Triple("  PM ", 12, 18))) {
            val v = f.time.indices.filter { f.time[it].toLocalDate() == day && f.time[it].hour in a..b }.map { f.temp[it] }
            segs += lab to p(9f, DIM, true)
            if (v.isEmpty()) segs += "–" to p(11f, DIM, true) else {
                segs += "${v.min().roundToInt()}" to p(11f, BLUE, true)
                segs += "–" to p(11f, MUTE, true)
                segs += "${v.max().roundToInt()}°" to p(11f, SUN, true)
            }
        }
        var rx = W - pad - segs.sumOf { it.second.measureText(it.first).toDouble() }.toFloat()
        val rangeStart = rx
        for ((t, pp) in segs) { c.drawText(t, rx, base, pp); rx += pp.measureText(t) }
        // Top-left: place + date
        val placeP = p(11f, INK, true)
        val dateS = " · " + now.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault()))
        val dateP = p(10f, DIM)
        val room = rangeStart - pad - 8 * d - dateP.measureText(dateS)
        val place = ellipsize(f.place.ifEmpty { "Current location" }, placeP, room)
        c.drawText(place, pad, base, placeP)
        c.drawText(dateS, pad + placeP.measureText(place), base, dateP)
        y += 18 * d

        // Hourly strip starting at the current hour
        var s = f.time.indexOfFirst { !it.isAfter(now) && it.plusHours(1).isAfter(now) }
        if (s < 0) s = max(0, f.time.indexOfFirst { it.isAfter(now) })
        val n = min(((W - 2 * pad) / (32 * d)).toInt().coerceIn(3, 14), f.time.size - s)
        if (n <= 0) return bmp
        val colW = (W - 2 * pad) / n
        val pillH = 12 * d; val pillY = H - pad - pillH + 2 * d
        val gTop = y + 30 * d + 16 * d; val gBot = max(gTop + 8 * d, pillY - 6 * d)
        val temps = (s until s + n).map { f.temp[it] }; val lo = temps.min(); val hi = temps.max(); val span = max(hi - lo, 1.0)
        val pts = temps.mapIndexed { i, t -> PointF(pad + colW * (i + 0.5f), (gTop + (hi - t) / span * (gBot - gTop)).toFloat()) }
        for (i in 0 until n) {
            val k = s + i; val cx = pts[i].x; val t = f.time[k]
            if (i > 0 && t.hour == 0) c.drawLine(cx - colW / 2, y, cx - colW / 2, H - pad, Paint().apply { color = 0xFF2A2F3A.toInt(); strokeWidth = d })
            val lab = if (i == 0) "Now" else String.format(Locale.US, "%02dh", t.hour)
            c.drawText(lab, cx, y + 9 * d, p(9f, if (i == 0) INK else DIM, i == 0, Paint.Align.CENTER))
            c.drawText(icon(f.code[k], f.isDay[k]), cx, y + 26 * d, p(13f, INK, false, Paint.Align.CENTER))
            val r = f.rain[k]
            val (bg, fg) = when { r < 10 -> 0 to MUTE; r < 30 -> 0 to 0xFFA8C7FA.toInt(); r < 50 -> 0xFFA8C7FA.toInt() to 0xFF0F1115.toInt()
                r < 70 -> 0xFF4285F4.toInt() to 0xFFFFFFFF.toInt(); else -> 0xFF1A46B8.toInt() to 0xFFFFFFFF.toInt() }
            val pw = min(26 * d, colW - 3 * d)
            if (bg != 0) c.drawRoundRect(RectF(cx - pw / 2, pillY, cx + pw / 2, pillY + pillH), 4 * d, 4 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            c.drawText("$r%", cx, pillY + 9 * d, p(8f, fg, r >= 30, Paint.Align.CENTER))
        }
        val path = Path(); pts.forEachIndexed { i, q -> if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN; style = Paint.Style.STROKE; strokeWidth = 1.6f * d; strokeJoin = Paint.Join.ROUND })
        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F1115.toInt() }
        val dotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN; style = Paint.Style.STROKE; strokeWidth = 2 * d }
        val tp = p(9f, INK, true, Paint.Align.CENTER)
        pts.forEachIndexed { i, q ->
            c.drawCircle(q.x, q.y, 2.5f * d, dotFill); c.drawCircle(q.x, q.y, 2.5f * d, dotRing)
            c.drawText("${temps[i].roundToInt()}°", q.x, q.y - 5 * d, tp)
        }
        return bmp
    }

    // One-row (4x1) layout: school ranges stacked on the left, hourly strip with curve on the right.
    fun drawSlim(ctx: Context, wDp: Int, hDp: Int, f: Forecast?): Bitmap {
        val d = ctx.resources.displayMetrics.density
        val W = (wDp * d).toInt().coerceIn(150, 1600); val H = (hDp * d).toInt().coerceIn(40, 400)
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        fun p(size: Float, color: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size * d; this.color = color; textAlign = align
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        c.drawRoundRect(RectF(0f, 0f, W.toFloat(), H.toFloat()), 16 * d, 16 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BG })
        val pad = 5 * d; val now = LocalDateTime.now()
        if (f == null) { c.drawText("Open the Hourly app to allow location", 10 * d, H / 2f + 4 * d, p(11f, DIM)); return bmp }

        // Left block
        val day: LocalDate = if (now.hour < 10) now.toLocalDate() else now.toLocalDate().plusDays(1)
        val lx = 10 * d; val midY = H / 2f
        c.drawText(if (now.hour < 10) "today" else "tmrw", lx, midY - 10 * d, p(8f, MUTE))
        var blockW = 0f
        listOf(Triple("AM ", 7, 12), Triple("PM ", 12, 18)).forEachIndexed { i, (lab, a, b) ->
            val v = f.time.indices.filter { f.time[it].toLocalDate() == day && f.time[it].hour in a..b }.map { f.temp[it] }
            val segs = if (v.isEmpty()) listOf(lab to p(8f, DIM, true), "–" to p(10f, DIM, true)) else listOf(
                lab to p(8f, DIM, true), "${v.min().roundToInt()}" to p(10f, BLUE, true),
                "–" to p(10f, MUTE, true), "${v.max().roundToInt()}°" to p(10f, SUN, true))
            var x = lx; val by = midY + 2 * d + i * 12 * d
            for ((t, pp) in segs) { c.drawText(t, x, by, pp); x += pp.measureText(t) }
            blockW = max(blockW, x - lx)
        }
        val sx = lx + blockW + 8 * d
        c.drawLine(sx - 4 * d, pad + 4 * d, sx - 4 * d, H - pad - 4 * d, Paint().apply { color = 0xFF2A2F3A.toInt(); strokeWidth = d })

        // Strip
        var s = f.time.indexOfFirst { !it.isAfter(now) && it.plusHours(1).isAfter(now) }
        if (s < 0) s = max(0, f.time.indexOfFirst { it.isAfter(now) })
        val avail = W - sx - pad
        val n = min((avail / (30 * d)).toInt().coerceIn(3, 14), f.time.size - s)
        if (n <= 0) return bmp
        val colW = avail / n
        val top = pad + 9 * d
        val pillH = 10 * d; val pillY = H - pad - pillH
        val gTop = top + 4 * d + 9 * d; val gBot = max(gTop + 4 * d, pillY - 4 * d)
        val temps = (s until s + n).map { f.temp[it] }; val lo = temps.min(); val hi = temps.max(); val span = max(hi - lo, 1.0)
        val pts = temps.mapIndexed { i, t -> PointF(sx + colW * (i + 0.5f), (gTop + (hi - t) / span * (gBot - gTop)).toFloat()) }
        val hourP = p(8f, DIM); val nowP = p(8f, INK, true); val iconP = p(9f, INK)
        for (i in 0 until n) {
            val k = s + i; val cx = pts[i].x; val t = f.time[k]
            if (i > 0 && t.hour == 0) c.drawLine(cx - colW / 2, pad, cx - colW / 2, H - pad, Paint().apply { color = 0xFF2A2F3A.toInt(); strokeWidth = d })
            // hour + icon on one line
            val lab = if (i == 0) "Now" else String.format(Locale.US, "%02d", t.hour)
            val lp = if (i == 0) nowP else hourP
            val ic = icon(f.code[k], f.isDay[k])
            val tw = lp.measureText(lab) + 2 * d + iconP.measureText(ic)
            c.drawText(lab, cx - tw / 2, top, lp)
            c.drawText(ic, cx - tw / 2 + lp.measureText(lab) + 2 * d, top + 0.5f * d, iconP)
            val r = f.rain[k]
            val (bg, fg) = when { r < 10 -> 0 to MUTE; r < 30 -> 0 to 0xFFA8C7FA.toInt(); r < 50 -> 0xFFA8C7FA.toInt() to 0xFF0F1115.toInt()
                r < 70 -> 0xFF4285F4.toInt() to 0xFFFFFFFF.toInt(); else -> 0xFF1A46B8.toInt() to 0xFFFFFFFF.toInt() }
            val pw = min(22 * d, colW - 3 * d)
            if (bg != 0) c.drawRoundRect(RectF(cx - pw / 2, pillY, cx + pw / 2, pillY + pillH), 3 * d, 3 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            c.drawText("$r%", cx, pillY + 7.5f * d, p(7f, fg, r >= 30, Paint.Align.CENTER))
        }
        val path = Path(); pts.forEachIndexed { i, q -> if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN; style = Paint.Style.STROKE; strokeWidth = 1.4f * d; strokeJoin = Paint.Join.ROUND })
        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F1115.toInt() }
        val dotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN; style = Paint.Style.STROKE; strokeWidth = 1.4f * d }
        val tp = p(8f, INK, true, Paint.Align.CENTER)
        pts.forEachIndexed { i, q ->
            c.drawCircle(q.x, q.y, 2f * d, dotFill); c.drawCircle(q.x, q.y, 2f * d, dotRing)
            c.drawText("${temps[i].roundToInt()}°", q.x, q.y - 4 * d, tp)
        }
        return bmp
    }

    private fun ellipsize(s: String, p: Paint, maxW: Float): String {
        if (p.measureText(s) <= maxW) return s
        var t = s; while (t.length > 1 && p.measureText("$t…") > maxW) t = t.dropLast(1)
        return "$t…"
    }
}
