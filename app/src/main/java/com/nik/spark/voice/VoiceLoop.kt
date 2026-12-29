package com.nik.spark.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import org.vosk.Model
import org.vosk.Recognizer
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/**
 * ONE continuous microphone stream - the mic is never switched on and off, so there are no beeps.
 * WAKE: offline Vosk listens only for "Hey Spark".  CAPTURE: records the request until you stop talking.
 * FOLLOW: for a few seconds after SPARK replies you can just keep talking.  BUSY: thinking / speaking.
 */
class VoiceLoop(private val c: Context, private val listener: Listener) {

    interface Listener {
        fun onWake()
        fun onUtterance(pcm: ByteArray)
        fun onNothingHeard()
        fun onFollowEnd()
    }

    enum class Mode { WAKE, FOLLOW, CAPTURE, BUSY }

    @Volatile var mode = Mode.WAKE
        private set
    @Volatile private var requested: Mode? = null
    @Volatile private var running = false
    private var model: Model? = null
    private var thread: Thread? = null

    /** Loads the model (slow, call off the main thread) and starts listening. */
    fun start(): Boolean {
        model = VoskModels.load(c) ?: return false
        running = true
        thread = Thread({ loop() }, "spark-voice").also { it.start() }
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

    @SuppressLint("MissingPermission")
    private fun loop() {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, 6400))
        } catch (e: Exception) { running = false; return }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); running = false; return }

        val wake = Recognizer(model!!, 16000f, WAKE_GRAMMAR)
        val buf = ByteArray(3200)                 // 100 ms
        val captured = ByteArrayOutputStream()
        var noise = 300.0
        var speech = false
        var silenceMs = 0
        var captureMs = 0
        var followMs = 0

        rec.startRecording()
        try {
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) { Thread.sleep(20); continue }
                requested?.let { m ->
                    requested = null
                    mode = m
                    captured.reset(); speech = false; silenceMs = 0; captureMs = 0; followMs = 0
                    wake.reset()
                }
                if (Speaker.isSpeaking) {          // never listen to our own voice
                    if (mode == Mode.WAKE) wake.reset()
                    continue
                }
                val level = rms(buf, n)
                val ms = n / 32
                val threshold = maxOf(noise * 3.0, 700.0)

                when (mode) {
                    Mode.WAKE -> {
                        if (level < noise * 3) noise = noise * 0.97 + level * 0.03
                        val hit = if (wake.acceptWaveForm(buf, n)) wake.result.contains("spark")
                                  else wake.partialResult.contains("spark")
                        if (hit) {
                            wake.reset()
                            mode = Mode.CAPTURE
                            captured.reset(); speech = false; silenceMs = 0; captureMs = 0
                            listener.onWake()
                        }
                    }
                    Mode.FOLLOW -> {
                        followMs += ms
                        if (level > threshold) {
                            mode = Mode.CAPTURE
                            captured.reset(); captured.write(buf, 0, n)
                            speech = true; silenceMs = 0; captureMs = ms
                        } else if (followMs > 8000) {
                            mode = Mode.WAKE
                            listener.onFollowEnd()
                        }
                    }
                    Mode.CAPTURE -> {
                        captured.write(buf, 0, n)
                        captureMs += ms
                        if (level > threshold) { speech = true; silenceMs = 0 } else silenceMs += ms
                        val end = (speech && silenceMs >= 1200) || captureMs >= 15_000 || (!speech && captureMs >= 5000)
                        if (end) {
                            mode = Mode.BUSY
                            if (speech) listener.onUtterance(captured.toByteArray()) else listener.onNothingHeard()
                            captured.reset()
                        }
                    }
                    Mode.BUSY -> { }
                }
            }
        } catch (e: Exception) {
        } finally {
            runCatching { rec.stop() }
            rec.release()
            runCatching { wake.close() }
        }
    }

    companion object {
        private const val WAKE_GRAMMAR = "[\"hey spark\", \"hi spark\", \"okay spark\", \"spark\", \"[unk]\"]"
    }
}
