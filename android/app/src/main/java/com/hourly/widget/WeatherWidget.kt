package com.hourly.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import androidx.work.*
import java.util.concurrent.TimeUnit

class WeatherWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        renderAll(ctx); schedule(ctx); refreshNow(ctx)
    }
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, opts: Bundle) = render(ctx, mgr, id)
    override fun onEnabled(ctx: Context) = schedule(ctx)

    companion object {
        fun renderAll(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx)
            m.getAppWidgetIds(ComponentName(ctx, WeatherWidget::class.java)).forEach { render(ctx, m, it) }
            for (k in listOf(SlimWidget::class.java, Slim3Widget::class.java, Slim2Widget::class.java))
                m.getAppWidgetIds(ComponentName(ctx, k)).forEach { render(ctx, m, it, true) }
        }

        fun render(ctx: Context, m: AppWidgetManager, id: Int, slim: Boolean = false) {
            val o = m.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 320
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: if (slim) 70 else 200
            val rv = RemoteViews(ctx.packageName, R.layout.widget)
            rv.setImageViewBitmap(R.id.img, if (slim) Render.drawSlim(ctx, w, h, Store.load(ctx)) else Render.draw(ctx, w, h, Store.load(ctx)))
            val open = PendingIntent.getActivity(ctx, 0, Intent(Intent.ACTION_VIEW, Uri.parse(SITE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            rv.setOnClickPendingIntent(R.id.img, open)
            m.updateAppWidget(id, rv)
        }

        private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("hourly-refresh", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES).setConstraints(net).build())
        }

        fun refreshNow(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniqueWork("hourly-now", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(net).build())
        }
    }
}

open class SlimWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        WeatherWidget.renderAll(ctx); WeatherWidget.schedule(ctx); WeatherWidget.refreshNow(ctx)
    }
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, opts: Bundle) = WeatherWidget.render(ctx, mgr, id, true)
    override fun onEnabled(ctx: Context) = WeatherWidget.schedule(ctx)
}

class Slim3Widget : SlimWidget()
class Slim2Widget : SlimWidget()

class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ok = try { Net.refresh(applicationContext) } catch (e: Exception) { false }
        WeatherWidget.renderAll(applicationContext) // also moves "Now" forward
        return if (ok || runAttemptCount >= 3) Result.success() else Result.retry()
    }
}
