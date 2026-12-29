package com.nik.spark.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.nik.spark.R
import com.nik.spark.core.Prefs
import com.nik.spark.device.TorchController
import com.nik.spark.service.SparkListenerService
import com.nik.spark.ui.MainActivity
import com.nik.spark.ui.SparkBus

/** Home-screen widget: orb (opens SPARK), mic, torch and sound buttons. */
class SparkWidget : AppWidgetProvider() {

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, views(c)) }
    }

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        when (i.action) {
            ACTION_TORCH -> { TorchController.toggle(c); refresh(c) }
            ACTION_SOUND -> SparkBus.toggleSound(c)
        }
    }

    companion object {
        const val ACTION_TORCH = "com.nik.spark.WIDGET_TORCH"
        const val ACTION_SOUND = "com.nik.spark.WIDGET_SOUND"

        private fun views(c: Context): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_spark)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            v.setOnClickPendingIntent(R.id.w_orb, PendingIntent.getActivity(c, 10, Intent(c, MainActivity::class.java), flags))
            v.setOnClickPendingIntent(R.id.w_mic, PendingIntent.getForegroundService(c, 11,
                Intent(c, SparkListenerService::class.java).setAction(SparkListenerService.ACTION_LISTEN), flags))
            v.setOnClickPendingIntent(R.id.w_torch, PendingIntent.getBroadcast(c, 12,
                Intent(c, SparkWidget::class.java).setAction(ACTION_TORCH), flags))
            v.setOnClickPendingIntent(R.id.w_sound, PendingIntent.getBroadcast(c, 13,
                Intent(c, SparkWidget::class.java).setAction(ACTION_SOUND), flags))
            v.setTextViewText(R.id.w_torch, if (TorchController.isOn()) "🔦 On" else "🔦 Torch")
            v.setTextViewText(R.id.w_sound, if (Prefs.soundOn(c)) "🔊 Sound" else "🔇 Muted")
            return v
        }

        fun refresh(c: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(c)
                val ids = mgr.getAppWidgetIds(ComponentName(c, SparkWidget::class.java))
                ids.forEach { mgr.updateAppWidget(it, views(c)) }
            }
        }
    }
}
