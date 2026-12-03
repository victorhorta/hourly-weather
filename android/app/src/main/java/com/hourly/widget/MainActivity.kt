package com.hourly.widget

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val d = resources.displayMetrics.density
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((24 * d).toInt(), (48 * d).toInt(), (24 * d).toInt(), (24 * d).toInt()); setBackgroundColor(0xFF0F1115.toInt()) }
        fun text(s: String, size: Float, color: Int) = TextView(this).apply { text = s; textSize = size; setTextColor(color); setPadding(0, 0, 0, (12 * d).toInt()) }
        fun button(s: String, on: () -> Unit) = Button(this).apply { text = s; isAllCaps = false; setOnClickListener { on() } }
        col.addView(text("Hourly weather widget", 22f, 0xFFE8EAED.toInt()))
        status = text("", 14f, 0xFF8AB4F8.toInt()); col.addView(status)
        col.addView(button("1. Allow location") {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        })
        col.addView(button("2. Allow location all the time (for background updates)") {
            if (Build.VERSION.SDK_INT >= 30) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            else requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
        })
        col.addView(button("3. Add widget to home screen") {
            val m = getSystemService(AppWidgetManager::class.java)
            if (m != null && m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(ComponentName(this, WeatherWidget::class.java), null, null)
            else status.text = "Long-press your home screen → Widgets → Hourly"
        })
        col.addView(button("Add 1-row widget (4×1 — resize down to 3×1 or 2×1)") {
            val m = getSystemService(AppWidgetManager::class.java)
            if (m != null && m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(ComponentName(this, SlimWidget::class.java), null, null)
            else status.text = "Long-press your home screen → Widgets → Hourly"
        })
        col.addView(button("Refresh now") { WeatherWidget.refreshNow(this); status.text = "Refreshing…" })
        col.addView(button("Open full forecast") { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITE))) })
        col.addView(text("\nOn step 2, open Permissions → Location → “Allow all the time”, and keep “Use precise location” on.", 13f, 0xFF9AA0A6.toInt()))
        col.gravity = Gravity.TOP
        setContentView(col)
    }

    override fun onResume() { super.onResume(); updateStatus() }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        updateStatus(); WeatherWidget.schedule(this); WeatherWidget.refreshNow(this)
    }

    private fun updateStatus() {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val bg = checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        status.text = when {
            fine && bg -> "✓ Location allowed all the time"
            Loc.granted(this) -> "Location allowed while using the app. Do step 2 so the widget can update on its own."
            else -> "Location not allowed yet."
        }
    }
}
