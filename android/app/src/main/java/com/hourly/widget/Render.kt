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
        c.drawRoundRect(RectF(0f, 0f, W.toFloat(), H.toFloat()), 22 * d, 22 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BG })
        val pad = 12 * d; var y = pad
        val now = LocalDateTime.now()
        val dateP = p(13f, INK, true, Paint.Align.RIGHT)
        c.drawText(now.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())), W - pad, y + 14 * d, dateP)
        val placeMax = W - 2 * pad - dateP.measureText("Wed, Sep 30") - 10 * d
        val placeP = p(14f, INK, true)
        val place = if (f == null) "Hourly" else "📍 " + f.place.ifEmpty { "Current location" }
        c.drawText(ellipsize(place, placeP, placeMax), pad, y + 14 * d, placeP)
        y += 22 * d
        if (f == null) {
            c.drawText("Open the Hourly app to allow location", pad, y + 18 * d, p(12f, DIM)); return bmp
        }
        val mins = (System.currentTimeMillis() - f.updated) / 60000
        c.drawText(if (mins < 1) "Updated just now" else if (mins < 60) "Updated ${mins}m ago" else "Updated ${mins / 60}h ago",
            W - pad, y + 4 * d, p(10f, MUTE, false, Paint.Align.RIGHT))
        y += 10 * d

        // School windows: today until 10:00, tomorrow afterwards
        if (H / d >= 150) {
            val day: LocalDate = if (now.hour < 10) now.toLocalDate() else now.toLocalDate().plusDays(1)
            val label = if (now.hour < 10) "TODAY" else "TOMORROW"
            val bw = (W - 2 * pad - 8 * d) / 2; val bh = 46 * d
            listOf(Triple("$label · 7:30–12", 7, 12), Triple("$label · 12–18", 12, 18)).forEachIndexed { i, (lab, a, b) ->
                val x = pad + i * (bw + 8 * d)
                c.drawRoundRect(RectF(x, y, x + bw, y + bh), 12 * d, 12 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARD })
                c.drawText(lab, x + 10 * d, y + 16 * d, p(10f, DIM))
                val v = f.time.indices.filter { f.time[it].toLocalDate() == day && f.time[it].hour in a..b }.map { f.temp[it] }
                var tx = x + 10 * d; val ty = y + 38 * d
                if (v.isEmpty()) c.drawText("–", tx, ty, p(18f, DIM, true)) else {
                    for ((s, col) in listOf("${v.min().roundToInt()}°" to BLUE, " / " to MUTE, "${v.max().roundToInt()}°" to SUN)) {
                        val pp = p(18f, col, true); c.drawText(s, tx, ty, pp); tx += pp.measureText(s)
                    }
                }
            }
            y += bh + 10 * d
        }

        // Hourly strip starting at the current hour
        var s = f.time.indexOfFirst { !it.isAfter(now) && it.plusHours(1).isAfter(now) }
        if (s < 0) s = max(0, f.time.indexOfFirst { it.isAfter(now) })
        val n = min(((W - 2 * pad) / (40 * d)).toInt().coerceIn(3, 14), f.time.size - s)
        if (n <= 0) return bmp
        val colW = (W - 2 * pad) / n
        val pillH = 16 * d; val pillY = H - pad - pillH
        val gTop = y + 46 * d + 14 * d; val gBot = max(gTop + 8 * d, pillY - 10 * d)
        val temps = (s until s + n).map { f.temp[it] }; val lo = temps.min(); val hi = temps.max(); val span = max(hi - lo, 1.0)
        val pts = temps.mapIndexed { i, t -> PointF(pad + colW * (i + 0.5f), (gTop + (hi - t) / span * (gBot - gTop)).toFloat()) }
        for (i in 0 until n) {
            val k = s + i; val cx = pts[i].x; val t = f.time[k]
            if (i > 0 && t.hour == 0) c.drawLine(cx - colW / 2, y, cx - colW / 2, H - pad, Paint().apply { color = 0xFF2A2F3A.toInt(); strokeWidth = d })
            val lab = if (i == 0) "Now" else String.format(Locale.US, "%02dh", t.hour)
            c.drawText(lab, cx, y + 12 * d, p(11f, if (i == 0) INK else DIM, i == 0, Paint.Align.CENTER))
            c.drawText(icon(f.code[k], f.isDay[k]), cx, y + 36 * d, p(17f, INK, false, Paint.Align.CENTER))
            val r = f.rain[k]
            val (bg, fg) = when { r < 10 -> 0 to MUTE; r < 30 -> 0 to 0xFFA8C7FA.toInt(); r < 50 -> 0xFFA8C7FA.toInt() to 0xFF0F1115.toInt()
                r < 70 -> 0xFF4285F4.toInt() to 0xFFFFFFFF.toInt(); else -> 0xFF1A46B8.toInt() to 0xFFFFFFFF.toInt() }
            val pw = min(32 * d, colW - 4 * d)
            if (bg != 0) c.drawRoundRect(RectF(cx - pw / 2, pillY, cx + pw / 2, pillY + pillH), 5 * d, 5 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            c.drawText("$r%", cx, pillY + 12 * d, p(10f, fg, r >= 30, Paint.Align.CENTER))
        }
        val path = Path(); pts.forEachIndexed { i, q -> if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN; style = Paint.Style.STROKE; strokeWidth = 2 * d; strokeJoin = Paint.Join.ROUND })
        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F1115.toInt() }
        val dotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN; style = Paint.Style.STROKE; strokeWidth = 2 * d }
        val tp = p(11f, INK, true, Paint.Align.CENTER)
        pts.forEachIndexed { i, q ->
            c.drawCircle(q.x, q.y, 3 * d, dotFill); c.drawCircle(q.x, q.y, 3 * d, dotRing)
            c.drawText("${temps[i].roundToInt()}°", q.x, q.y - 7 * d, tp)
        }
        return bmp
    }

    private fun ellipsize(s: String, p: Paint, maxW: Float): String {
        if (p.measureText(s) <= maxW) return s
        var t = s; while (t.length > 1 && p.measureText("$t…") > maxW) t = t.dropLast(1)
        return "$t…"
    }
}
