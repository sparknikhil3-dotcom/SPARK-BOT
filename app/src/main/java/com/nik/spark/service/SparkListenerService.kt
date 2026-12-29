package com.nik.spark.service

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nik.spark.R
import com.nik.spark.SparkApp
import com.nik.spark.brain.LocalLlm
import com.nik.spark.brain.SparkBrain
import com.nik.spark.core.Prefs
import com.nik.spark.core.ProblemLog
import com.nik.spark.device.ShakeDetector
import com.nik.spark.device.SosManager
import com.nik.spark.device.TorchController
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.reminders.ReminderType
import com.nik.spark.ui.MainActivity
import com.nik.spark.ui.OrbState
import com.nik.spark.ui.SparkBus
import com.nik.spark.voice.Speaker
import com.nik.spark.voice.VoiceLoop
import com.nik.spark.voice.VoiceStyle
import com.nik.spark.voice.VoskModels
import com.nik.spark.widget.SparkWidget
import com.nik.spark.work.PunchManager
import com.nik.spark.work.WifiHelper

/**
 * Always-on SPARK: offline "Hey Spark" on one continuous mic stream, interruptible speech,
 * live captions, offline-first brain, shake torch, battery guardian, office Wi-Fi punch triggers.
 */
class SparkListenerService : Service(), VoiceLoop.Listener {

    private val main = Handler(Looper.getMainLooper())
    private lateinit var brain: SparkBrain
    private var loop: VoiceLoop? = null
    private val shake = ShakeDetector { TorchController.toggle(this); SparkWidget.refresh(this) }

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
                proactive("${n()}, battery is at $level percent. Please plug in or turn on battery saver.")
            }
            if (level > 20) lowWarned = false
            if (charging && level >= 100 && !fullWarned) {
                fullWarned = true
                proactive("${n()}, you're fully charged. You can unplug now.")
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
        if (!startAsForeground()) { stopSelf(); return }
        running = true
        brain = SparkBrain(this)
        shake.start(this)
        ContextCompat.registerReceiver(this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        lastSsid = WifiHelper.currentSsid(this)
        watchWifi()
        startLoop()
        if (LocalLlm.isReady(this)) LocalLlm.preload(this)
        if (com.nik.spark.voice.KokoroTts.isReady(this)) com.nik.spark.voice.KokoroTts.preload(this)
        proactive("Online and ready. Welcome back, ${n()}.")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_LISTEN -> {
                Speaker.stop(keepRemaining = true)
                loop?.listenNow()
                SparkBus.setOrb(OrbState.LISTENING)
            }
            ACTION_RELOAD -> startLoop()
            ACTION_TOGGLE_SOUND -> SparkBus.toggleSound(this)
            ACTION_REFRESH -> updateNotification()
        }
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val listen = PendingIntent.getService(this, 1, Intent(this, SparkListenerService::class.java).setAction(ACTION_LISTEN), flags)
        val sound = PendingIntent.getService(this, 2, Intent(this, SparkListenerService::class.java).setAction(ACTION_TOGGLE_SOUND), flags)
        val on = Prefs.soundOn(this)
        return NotificationCompat.Builder(this, SparkApp.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_spark)
            .setContentTitle("SPARK is active")
            .setContentText(if (on) "Say \"Hey Spark\" anytime" else "Sound off · replies as messages")
            .setContentIntent(open)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, "🎙 Talk", listen)
            .addAction(0, if (on) "🔇 Mute" else "🔊 Sound on", sound)
            .build()
    }

    private fun updateNotification() {
        runCatching { NotificationManagerCompat.from(this).notify(42, buildNotification()) }
    }

    private fun startAsForeground(): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        return try {
            ServiceCompat.startForeground(this, 42, buildNotification(),
                if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
            true
        } catch (e: Exception) { ProblemLog.add("service", e); false }
    }

    // ---------------- Voice loop ----------------

    private fun startLoop() {
        loop?.stop()
        loop = null
        if (!VoskModels.isReady(this)) {
            SparkBus.setStatus("\"Hey Spark\" is off · download it in Downloads")
            return
        }
        SparkBus.setStatus("Starting \"Hey Spark\"…")
        val l = VoiceLoop(this, this)
        Thread {
            val ok = l.start()
            main.post {
                if (ok) { loop = l; SparkBus.setStatus("Listening for \"" + Prefs.wakeWords(this).firstOrNull().orEmpty() + "\" · mic: " + Prefs.micMode(this).lowercase()) }
                else { SparkBus.setStatus("Couldn't start the microphone"); ProblemLog.add("mic", "voice loop failed to start") }
            }
        }.start()
    }

    override fun onWake(phrase: String) {
        main.post {
            Speaker.stop(keepRemaining = true)
            SparkBus.setOrb(OrbState.LISTENING)
            SparkBus.setCaption("")
            SparkBus.postWake(phrase + " ✅  " + java.text.SimpleDateFormat("h:mm:ss a", java.util.Locale.US).format(java.util.Date()))
            buzz()
            if (Prefs.getBool(this, "wake_chime", true)) wakeChime()
        }
    }

    override fun onHearing(text: String, level: Float) = SparkBus.postHearing(text, level)

    override fun onLoopDied() {
        main.post {
            loop = null
            SparkBus.setStatus("Mic stopped · restarting…")
            main.postDelayed({ if (running && loop == null) startLoop() }, 3000)
        }
    }

    private fun wakeChime() {
        runCatching {
            val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 45)
            tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 120)
            main.postDelayed({ tg.release() }, 400)
        }
    }

    override fun onCaption(text: String) = SparkBus.setCaption(text)

    override fun onBarge(kind: String) {
        main.post {
            Speaker.stop(keepRemaining = true)
            if (kind == "wake") {
                SparkBus.setOrb(OrbState.LISTENING)
                SparkBus.setCaption("")
                buzz()
            } else {
                loop?.idle()
                SparkBus.setOrb(if (SosManager.active) OrbState.ALERT else OrbState.IDLE)
            }
        }
    }

    override fun onUtterance(pcm: ByteArray, text: String) {
        main.post {
            SparkBus.setOrb(OrbState.THINKING)
            brain.handleAudio(pcm, text, isLocked()) { out ->
                SparkBus.setCaption("")
                if (out.heard.isNotBlank()) SparkBus.add(true, out.heard)
                respond(out, false)
            }
        }
    }

    override fun onNothingHeard() {
        main.post { SparkBus.setCaption(""); respond(SparkBrain.Out("", "Yes, ${n()}?", followUp = true), false) }
    }

    override fun onFollowEnd() {
        main.post { SparkBus.setOrb(if (SosManager.active) OrbState.ALERT else OrbState.IDLE) }
    }

    private fun proactive(text: String) = respond(SparkBrain.Out("", text, style = VoiceStyle.SMOOTH_AI), true)

    private fun respond(out0: SparkBrain.Out, proactive: Boolean) {
        if (out0.resume) {
            loop?.busy()
            SparkBus.setOrb(OrbState.SPEAKING)
            if (!Speaker.resume(this) { after(out0, false) }) after(out0, false)
            return
        }
        var out = out0
        if (!proactive && Speaker.hasRemaining() && out.reply.isNotBlank()) {
            out = out.copy(reply = out.reply + " Shall I continue the story?", followUp = true)
        }
        if (out.reply.isBlank()) { loop?.idle(); return }
        SparkBus.add(false, out.reply)
        loop?.busy()
        SparkBus.setOrb(if (out.alert) OrbState.ALERT else OrbState.SPEAKING)
        if (Prefs.mode(this) == "SILENT" || !Prefs.soundOn(this)) {
            if (Prefs.mode(this) == "SILENT") postText(out.reply)
            after(out, proactive)
            return
        }
        val style = if (Prefs.mode(this) == "JARVIS" && out.style == VoiceStyle.BUDDY) VoiceStyle.SMOOTH_AI else out.style
        val final = out
        Speaker.speak(this, out.reply, Prefs.replyVoice(this), style) { interrupted ->
            if (!interrupted) after(final, proactive)
        }
    }

    private fun after(out: SparkBrain.Out, proactive: Boolean) {
        val l = loop
        val keepTalking = out.followUp || (!proactive && Prefs.getBool(this, "continuous", true))
        if (l != null && keepTalking) {
            l.followUp()
            SparkBus.setOrb(OrbState.LISTENING)
        } else {
            l?.idle()
            SparkBus.setOrb(if (SosManager.active) OrbState.ALERT else OrbState.IDLE)
        }
    }

    private fun buzz() {
        runCatching {
            val v: Vibrator = if (Build.VERSION.SDK_INT >= 31)
                getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 70, 60, 70), -1))
        }
    }

    private fun isLocked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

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
                proactive("Hey ${n()}, you've reached office. Make punch in.")
            }
            if (wasOffice && !isOffice) {
                main.postDelayed({
                    if (!lastSsid.equals(office, true) && PunchManager.isPunchedInNotOut(this)) {
                        val msg = "Hey ${n()}, you left office without punching out. Make punch out."
                        proactive(msg)
                        ReminderScheduler.nag(this, ReminderType.PUNCH_OUT.code, ReminderType.PUNCH_OUT, msg, 10)
                    }
                }, 120_000)
            }
        }
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacksAndMessages(null)
        loop?.stop()
        loop = null
        shake.stop(this)
        runCatching { unregisterReceiver(batteryReceiver) }
        netCallback?.let { cb -> runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb) } }
        SparkBus.setStatus("\"Hey Spark\" is off")
        super.onDestroy()
    }

    companion object {
        const val ACTION_LISTEN = "com.nik.spark.LISTEN"
        const val ACTION_RELOAD = "com.nik.spark.RELOAD"
        const val ACTION_TOGGLE_SOUND = "com.nik.spark.TOGGLE_SOUND"
        const val ACTION_REFRESH = "com.nik.spark.REFRESH"
        @Volatile var running = false
            private set

        private fun send(c: Context, action: String?) {
            val i = Intent(c, SparkListenerService::class.java)
            action?.let { i.action = it }
            runCatching { ContextCompat.startForegroundService(c, i) }
        }

        fun start(c: Context) = send(c, null)
        fun listenNow(c: Context) = send(c, ACTION_LISTEN)
        fun restart(c: Context) { if (running) send(c, ACTION_RELOAD) }
        fun refreshNotification(c: Context) { if (running) send(c, ACTION_REFRESH) }
        fun stop(c: Context) { c.stopService(Intent(c, SparkListenerService::class.java)) }
    }
}
