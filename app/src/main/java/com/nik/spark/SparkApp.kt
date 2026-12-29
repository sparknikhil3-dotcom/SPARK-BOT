package com.nik.spark

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.nik.spark.brain.LocalLlm
import com.nik.spark.core.ProblemLog
import com.nik.spark.models.Downloads
import com.nik.spark.service.SparkListenerService
import com.nik.spark.ui.SparkBus
import com.nik.spark.voice.KokoroTts

class SparkApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ProblemLog.init(this)
        SparkBus.loadSound(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, "SPARK active", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDER, "SPARK reminders", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) }
        )
        nm.createNotificationChannel(NotificationChannel(CH_SOS, "SPARK SOS", NotificationManager.IMPORTANCE_HIGH))
        Downloads.onChanged = { id ->
            when {
                id == "vosk" -> SparkListenerService.restart(this)
                id == "voices" -> { KokoroTts.reset(); KokoroTts.preload(this) }
                id.startsWith("brain") -> LocalLlm.reset()
            }
        }
    }

    companion object {
        const val CH_SERVICE = "spark_service"
        const val CH_REMINDER = "spark_reminders"
        const val CH_SOS = "spark_sos"
    }
}
