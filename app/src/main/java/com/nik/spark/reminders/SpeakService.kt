package com.nik.spark.reminders

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nik.spark.R
import com.nik.spark.SparkApp
import com.nik.spark.voice.AiVoices
import com.nik.spark.voice.Speaker

/** Short-lived service: chime, then speaks a reminder in its chosen voice, even on the lock screen. */
class SpeakService : Service() {
    private var jobs = 0
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = NotificationCompat.Builder(this, SparkApp.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_spark).setContentTitle("SPARK is speaking").setSilent(true).build()
        ServiceCompat.startForeground(this, 77, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)

        val text = intent?.getStringExtra("text")
        if (text.isNullOrBlank()) { if (jobs <= 0) stopSelf(); return START_NOT_STICKY }
        val type = runCatching { ReminderType.valueOf(intent.getStringExtra("type") ?: "") }.getOrDefault(ReminderType.CUSTOM)
        if (intent.getBooleanExtra("loud", false)) {
            val am = getSystemService(AudioManager::class.java)
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        }
        jobs++
        Chime.play()
        main.postDelayed({
            Speaker.speak(this, text, Messages.voiceId(this, type), type.defaultVoice, AiVoices.tone(type), alarm = true, reminder = true) {
                jobs--
                if (jobs <= 0) stopSelf()
            }
        }, 450)
        main.postDelayed({ stopSelf() }, 120_000)
        return START_NOT_STICKY
    }

    companion object {
        fun say(c: Context, text: String, type: ReminderType, loud: Boolean = false) {
            val i = Intent(c, SpeakService::class.java)
                .putExtra("text", text).putExtra("type", type.name).putExtra("loud", loud)
            runCatching { ContextCompat.startForegroundService(c, i) }
        }
    }
}

object Chime {
    fun play() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 60)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 300)
            Handler(Looper.getMainLooper()).postDelayed({ tg.release() }, 700)
        } catch (_: Exception) { }
    }
}
