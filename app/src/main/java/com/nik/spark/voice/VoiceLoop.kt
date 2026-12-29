package com.nik.spark.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import com.nik.spark.core.Prefs
import com.nik.spark.core.ProblemLog
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/**
 * ONE continuous mic stream (no on/off beeps) with echo cancellation, so SPARK can hear you
 * even while it is talking.
 *  WAKE    offline "Hey Spark" detection
 *  CAPTURE records your request + live captions (offline)
 *  FOLLOW  a few seconds after a reply where you can just keep talking
 *  BUSY    thinking; while SPARK speaks, only "Hey Spark" / "stop" can interrupt
 */
class VoiceLoop(private val c: Context, private val listener: Listener) {

    interface Listener {
        fun onWake()
        fun onCaption(text: String)
        fun onUtterance(pcm: ByteArray, text: String)
        fun onNothingHeard()
        fun onFollowEnd()
        fun onBarge(kind: String)        // "wake" or "stop"
    }

    enum class Mode { WAKE, FOLLOW, CAPTURE, BUSY }

    @Volatile var mode = Mode.WAKE
        private set
    @Volatile private var requested: Mode? = null
    @Volatile private var running = false
    private var model: Model? = null

    fun start(): Boolean {
        model = VoskModels.load(c) ?: return false
        running = true
        Thread({ loop() }, "spark-voice").start()
        return true
    }

    fun stop() { running = false }
    fun listenNow() { requested = Mode.CAPTURE }
    fun followUp() { requested = Mode.FOLLOW }
    fun idle() { requested = Mode.WAKE }
    fun busy() { requested = Mode.BUSY }

    private fun rms(b: ByteArray, n: Int): Double {
        var sum = 0.0
        var i = 0
        while (i + 1 < n) {
            val s = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xff)).toShort().toDouble()
            sum += s * s
            i += 2
        }
        return sqrt(sum / maxOf(1, n / 2))
    }

    private fun text(json: String, key: String) = runCatching { JSONObject(json).optString(key) }.getOrDefault("").trim()

    @SuppressLint("MissingPermission")
    private fun loop() {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, 6400))
        } catch (e: Exception) { ProblemLog.add("mic", e); running = false; return }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); ProblemLog.add("mic", "could not open microphone"); running = false; return }
        val aec = runCatching { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(rec.audioSessionId)?.apply { setEnabled(true) } else null }.getOrNull()
        val ns = runCatching { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(rec.audioSessionId)?.apply { setEnabled(true) } else null }.getOrNull()

        val m = model!!
        val wake = Recognizer(m, 16000f, WAKE_GRAMMAR)
        val barge = Recognizer(m, 16000f, BARGE_GRAMMAR)
        val full = Recognizer(m, 16000f)
        val buf = ByteArray(3200)                    // 100 ms
        val captured = ByteArrayOutputStream()
        var noise = 300.0
        var speech = false
        var silenceMs = 0
        var captureMs = 0
        var followMs = 0
        var bargePeak = 0.0
        var lastCaption = ""

        fun resetCapture() {
            captured.reset(); speech = false; silenceMs = 0; captureMs = 0; followMs = 0
            full.reset(); lastCaption = ""
        }

        rec.startRecording()
        try {
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) { Thread.sleep(20); continue }
                requested?.let { r -> requested = null; mode = r; resetCapture(); wake.reset() }

                val sens = Prefs.wakeSensitivity(c)                 // 1..10
                val level = rms(buf, n)
                val ms = n / 32
                val threshold = maxOf(noise * (3.8 - sens * 0.18), 950.0 - sens * 55)

                // ---------- While SPARK is talking: listen only for an interruption ----------
                if (Speaker.isSpeaking && mode != Mode.CAPTURE) {
                    if (level > bargePeak) bargePeak = level
                    val bargeMin = maxOf(noise * 5.0, 2600.0 - sens * 140)
                    if (barge.acceptWaveForm(buf, n)) {
                        val t = text(barge.result, "text")
                        val loud = bargePeak > bargeMin
                        bargePeak = 0.0
                        if (loud && t.contains("spark")) { barge.reset(); mode = Mode.CAPTURE; resetCapture(); listener.onBarge("wake") }
                        else if (loud && (t == "stop" || t == "pause" || t == "stop it")) { barge.reset(); listener.onBarge("stop") }
                    }
                    continue
                }

                when (mode) {
                    Mode.WAKE -> {
                        if (level < noise * 3) noise = noise * 0.97 + level * 0.03
                        val hit = if (wake.acceptWaveForm(buf, n)) text(wake.result, "text").contains("spark")
                                  else sens >= 5 && text(wake.partialResult, "partial").contains("spark")
                        if (hit) {
                            wake.reset()
                            mode = Mode.CAPTURE
                            resetCapture()
                            listener.onWake()
                        }
                    }
                    Mode.FOLLOW -> {
                        followMs += ms
                        if (level > threshold) {
                            mode = Mode.CAPTURE
                            resetCapture()
                            captured.write(buf, 0, n); full.acceptWaveForm(buf, n)
                            speech = true; captureMs = ms
                        } else if (followMs > 8000) {
                            mode = Mode.WAKE
                            listener.onFollowEnd()
                        }
                    }
                    Mode.CAPTURE -> {
                        captured.write(buf, 0, n)
                        captureMs += ms
                        full.acceptWaveForm(buf, n)
                        val cap = text(full.partialResult, "partial")
                        if (cap.isNotBlank() && cap != lastCaption) { lastCaption = cap; listener.onCaption(cap) }
                        if (level > threshold) { speech = true; silenceMs = 0 } else silenceMs += ms
                        val end = (speech && silenceMs >= 1100) || captureMs >= 15_000 || (!speech && captureMs >= 5000)
                        if (end) {
                            mode = Mode.BUSY
                            val said = text(full.finalResult, "text").ifBlank { lastCaption }
                            if (speech) listener.onUtterance(captured.toByteArray(), said) else listener.onNothingHeard()
                            resetCapture()
                        }
                    }
                    Mode.BUSY -> { }
                }
            }
        } catch (e: Exception) {
            ProblemLog.add("mic", e)
        } finally {
            runCatching { rec.stop() }
            rec.release()
            runCatching { aec?.release(); ns?.release() }
            runCatching { wake.close(); barge.close(); full.close() }
        }
    }

    companion object {
        private const val WAKE_GRAMMAR = "[\"hey spark\", \"hi spark\", \"okay spark\", \"spark\", \"[unk]\"]"
        private const val BARGE_GRAMMAR = "[\"hey spark\", \"spark\", \"okay spark\", \"stop\", \"stop it\", \"pause\", \"[unk]\"]"
    }
}
