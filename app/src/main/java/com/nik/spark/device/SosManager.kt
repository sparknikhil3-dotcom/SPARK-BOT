package com.nik.spark.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.nik.spark.core.Prefs

/** "Spark help": SOS torch blink, loud siren, SMS with live location, then a call. */
object SosManager {
    private var player: MediaPlayer? = null
    @Volatile var active = false
        private set

    fun trigger(c: Context): String {
        active = true
        TorchController.blinkSos(c)
        startSiren(c)
        val number = Prefs.emergencyNumber(c)
        if (number.isBlank()) return "SOS active. Torch and siren are on. Add an emergency contact in Settings so I can alert someone."
        sendLocationAndCall(c, number)
        return "SOS active. Alerting your emergency contact and sharing your location."
    }

    fun stop(c: Context): String {
        active = false
        TorchController.stopBlink()
        stopSiren()
        return "SOS stopped. I hope you're okay, ${Prefs.name(c)}."
    }

    private fun startSiren(c: Context) {
        try {
            stopSiren()
            val am = c.getSystemService(AudioManager::class.java)
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                setDataSource(c, uri)
                isLooping = true
                prepare()
                start()
            }
            Handler(Looper.getMainLooper()).postDelayed({ stopSiren() }, 60_000)
        } catch (_: Exception) { }
    }

    private fun stopSiren() {
        runCatching { player?.stop(); player?.release() }
        player = null
    }

    @SuppressLint("MissingPermission")
    private fun sendLocationAndCall(c: Context, number: String) {
        val name = Prefs.name(c)
        val hasLoc = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasLoc) {
            sms(c, number, "SPARK SOS: $name needs help. Location unavailable.")
            CallHelper.call(c, number)
            return
        }
        LocationServices.getFusedLocationProviderClient(c)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
            .addOnSuccessListener { loc ->
                val link = if (loc != null) "https://maps.google.com/?q=${loc.latitude},${loc.longitude}" else "unavailable"
                sms(c, number, "SPARK SOS: $name needs help. Live location: $link")
                CallHelper.call(c, number)
            }
            .addOnFailureListener {
                sms(c, number, "SPARK SOS: $name needs help. Location unavailable.")
                CallHelper.call(c, number)
            }
    }

    private fun sms(c: Context, number: String, text: String) {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            val sm: SmsManager = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java)
            else @Suppress("DEPRECATION") SmsManager.getDefault()
            sm.sendTextMessage(number, null, text, null, null)
        }
    }
}
