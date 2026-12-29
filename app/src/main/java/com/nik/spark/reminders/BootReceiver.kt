package com.nik.spark.reminders

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nik.spark.R
import com.nik.spark.SparkApp
import com.nik.spark.ui.MainActivity

/** Restores reminders after a restart. Android does not allow mic services to start at boot,
 *  so SPARK asks Nik to tap once to turn "Hey Spark" back on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED) return
        ReminderScheduler.rescheduleAll(c)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(c, SparkApp.CH_REMINDER)
            .setSmallIcon(R.drawable.ic_spark)
            .setContentTitle("SPARK is ready")
            .setContentText("Reminders restored. Tap to turn on \"Hey Spark\" listening.")
            .setContentIntent(open).setAutoCancel(true).build()
        NotificationManagerCompat.from(c).notify(9, n)
    }
}
