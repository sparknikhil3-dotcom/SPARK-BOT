package com.nik.spark.service

import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nik.spark.R
import com.nik.spark.SparkApp
import com.nik.spark.brain.CommandExecutor
import com.nik.spark.brain.CommandExecutor.Reply
import com.nik.spark.brain.IntentParser
import com.nik.spark.core.Prefs
import com.nik.spark.device.ShakeDetector
import com.nik.spark.device.TorchController
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.reminders.ReminderType
import com.nik.spark.ui.MainActivity
import com.nik.spark.voice.SparkVoice
import com.nik.spark.voice.VoiceStyle
import com.nik.spark.work.PunchManager
import com.nik.spark.work.WifiHelper

/**
 * Always-on SPARK: listens for "Hey Spark" (also on the lock screen), double-shake torch,
 * battery guardian, and office Wi-Fi punch triggers with missed-punch protection.
 */
class SparkListenerService : Service(), RecognitionListener {

    private val main = Handler(Looper.getMainLooper())
    private lateinit var voice: SparkVoice
    private lateinit var brain: CommandExecutor
    private var recognizer: SpeechRecognizer? = null
    private var speaking = false
    private var awake = false
    private var stopped = false
    private val restartRunnable = Runnable { startListening() }
    private val sleepRunnable = Runnable { awake = false }

    private val shake = ShakeDetector { TorchController.toggle(this) }

    private var lowWarned = false
    private var fullWarned = false
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / scale
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            if (level in 0..15 && !charging && !lowWarned) {
                lowWarned = true
                say(Reply("${n()}, battery is at $level percent. Please plug in or turn on battery saver.", VoiceStyle.SMOOTH_AI))
            }
            if (level > 20) lowWarned = false
            if (charging && level >= 100 && !fullWarned) {
                fullWarned = true
                say(Reply("${n()}, fully charged. You can unplug now.", VoiceStyle.SMOOTH_AI))
            }
            if (!charging) fullWarned = false
        }
    }

    private var lastSsid = ""
    private var netCallback: ConnectivityManager.NetworkCallback? = null

    private fun n() = Prefs.name(this)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        brain = CommandExecutor(this)
        voice = SparkVoice(this) { say(Reply("SPARK online. Welcome back, ${n()}.", VoiceStyle.SMOOTH_AI)) }
        shake.start(this)
        ContextCompat.registerReceiver(this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        lastSsid = WifiHelper.currentSsid(this)
        watchWifi()
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            createRecognizer()
            startListening()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun startAsForeground() {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notif = NotificationCompat.Builder(this, SparkApp.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_spark)
            .setContentTitle("SPARK is active")
            .setContentText("Say \"Hey Spark\" anytime")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(this, 42, notif,
            if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
    }

    // ---------------- Wake word + speech ----------------

    private fun createRecognizer() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { it.setRecognitionListener(this) }
    }

    private fun startListening() {
        if (stopped || speaking) return
        val r = recognizer ?: return
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        try { r.startListening(i) } catch (e: Exception) { restart(1000) }
    }

    private fun restart(delay: Long = 250) {
        main.removeCallbacks(restartRunnable)
        main.postDelayed(restartRunnable, delay)
    }

    override fun onResults(results: Bundle?) {
        handleHeard(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())
        restart()
    }

    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> { createRecognizer(); restart(800) }
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> restart(150)
            else -> restart(1000)
        }
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private fun handleHeard(results: List<String>) {
        if (results.isEmpty()) return
        val heard = results.firstOrNull { IntentParser.WAKE.containsMatchIn(it.lowercase()) } ?: results[0]
        val woke = IntentParser.WAKE.containsMatchIn(heard.lowercase())
        if (!woke && !awake && !brain.awaitingCallName) return
        val command = if (woke) IntentParser.stripWake(heard) else heard
        if (command.isBlank()) {
            say(Reply("Yes, ${n()}?", followUp = true))
            return
        }
        awake = false
        brain.handle(command, isLocked()) { reply -> say(reply) }
    }

    private fun isLocked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun say(r: Reply) {
        if (r.followUp) {
            awake = true
            main.removeCallbacks(sleepRunnable)
            main.postDelayed(sleepRunnable, 12_000)
        }
        if (Prefs.mode(this) == "SILENT") { postText(r.text); return }
        speaking = true
        recognizer?.cancel()
        val style = if (Prefs.mode(this) == "JARVIS" && r.style == VoiceStyle.BUDDY) VoiceStyle.SMOOTH_AI else r.style
        voice.speak(r.text, style) { speaking = false; restart(300) }
        main.postDelayed({ if (speaking) { speaking = false; restart() } }, 30_000L + r.text.length * 90L)
    }

    private fun postText(text: String) {
        runCatching {
            val notif = NotificationCompat.Builder(this, SparkApp.CH_REMINDER)
                .setSmallIcon(R.drawable.ic_spark).setContentTitle("SPARK").setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).build()
            NotificationManagerCompat.from(this).notify(43, notif)
        }
    }

    // ---------------- Office Wi-Fi: punch triggers ----------------

    private fun watchWifi() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        val cb: ConnectivityManager.NetworkCallback = if (Build.VERSION.SDK_INT >= 31) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    onSsid(WifiHelper.clean((caps.transportInfo as? WifiInfo)?.ssid))
                }
                override fun onLost(network: Network) { onSsid("") }
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    main.postDelayed({ onSsid(WifiHelper.currentSsid(this@SparkListenerService)) }, 1500)
                }
                override fun onLost(network: Network) { onSsid("") }
            }
        }
        netCallback = cb
        runCatching { cm.registerNetworkCallback(req, cb) }
    }

    private fun onSsid(ssid: String) {
        main.post {
            val office = Prefs.officeSsid(this)
            if (office.isBlank() || ssid == lastSsid) { lastSsid = ssid; return@post }
            val wasOffice = lastSsid.equals(office, true)
            val isOffice = ssid.equals(office, true)
            lastSsid = ssid
            if (isOffice && !wasOffice && PunchManager.todayIn(this) == null) {
                say(Reply("Hey ${n()}, you've reached office. Make punch in.", VoiceStyle.SMOOTH_AI))
            }
            if (wasOffice && !isOffice) {
                // wait 2 minutes so a short Wi-Fi drop doesn't cause a false alarm
                main.postDelayed({
                    if (!lastSsid.equals(office, true) && PunchManager.isPunchedInNotOut(this)) {
                        val msg = "Hey ${n()}, you left office without punching out. Make punch out."
                        say(Reply(msg, VoiceStyle.SMOOTH_AI))
                        ReminderScheduler.nag(this, ReminderType.PUNCH_OUT.code, ReminderType.PUNCH_OUT, msg, 10)
                    }
                }, 120_000)
            }
        }
    }

    override fun onDestroy() {
        stopped = true
        main.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        voice.shutdown()
        shake.stop(this)
        runCatching { unregisterReceiver(batteryReceiver) }
        netCallback?.let { cb -> runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb) } }
        super.onDestroy()
    }

    companion object {
        fun start(c: Context) {
            runCatching { ContextCompat.startForegroundService(c, Intent(c, SparkListenerService::class.java)) }
        }
        fun stop(c: Context) { c.stopService(Intent(c, SparkListenerService::class.java)) }
    }
}
