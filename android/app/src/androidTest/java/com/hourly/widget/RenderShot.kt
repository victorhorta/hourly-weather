package com.hourly.widget

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import kotlin.math.sin

// Renders the widget with sample data at common home-screen sizes and saves PNGs for review.
@RunWith(AndroidJUnit4::class)
class RenderShot {
    @Test fun shots() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val start = LocalDate.now().atStartOfDay()
        val n = 72; val codes = listOf(0, 1, 2, 3, 3, 61, 61, 80, 95, 2, 1, 0)
        val f = Forecast(
            (0 until n).map { start.plusHours(it.toLong()) },
            (0 until n).map { 17 + 6 * sin((it - 9) / 24.0 * 2 * Math.PI) },
            (0 until n).map { (it * 17) % 100 },
            (0 until n).map { codes[(it / 3) % codes.size] },
            (0 until n).map { (it % 24) in 6..18 },
            "Vila Madalena, São Paulo", System.currentTimeMillis()
        )
        val out = ctx.getExternalFilesDir(null)!!
        for ((w, h) in listOf(330 to 170, 330 to 110, 250 to 140)) {
            val b = Render.draw(ctx, w, h, f)
            File(out, "widget_${w}x$h.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        for ((w, h) in listOf(330 to 70, 330 to 55, 400 to 80, 245 to 65, 160 to 65, 120 to 65)) {
            val b = Render.drawSlim(ctx, w, h, f)
            File(out, "slim_${w}x$h.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        File(out, "widget_empty.png").outputStream().use { Render.draw(ctx, 330, 170, null).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
