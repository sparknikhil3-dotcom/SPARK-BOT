package com.nik.spark

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class SparkApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, "SPARK active", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDER, "SPARK reminders", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) }
        )
        nm.createNotificationChannel(NotificationChannel(CH_SOS, "SPARK SOS", NotificationManager.IMPORTANCE_HIGH))
    }

    companion object {
        const val CH_SERVICE = "spark_service"
        const val CH_REMINDER = "spark_reminders"
        const val CH_SOS = "spark_sos"
    }
}
