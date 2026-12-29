package com.nik.spark.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.nik.spark.core.Prefs
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * One place for all speech. "ai:<Name>" voices use Gemini TTS; anything else (or no internet / no key)
 * falls back to the phone's own voice. While SPARK speaks, the wake-word listener ignores the mic.
 */
object Speaker {
    private val main = Handler(Looper.getMainLooper())
    private val active = AtomicInteger(0)
    private var device: SparkVoice? = null

    val isSpeaking: Boolean get() = active.get() > 0

    private fun device(c: Context): SparkVoice = device ?: SparkVoice(c.applicationContext).also { device = it }

    /** Must be called on the main thread. May be empty until the phone's TTS engine is ready. */
    fun deviceVoices(c: Context): List<String> = device(c).voiceNames()

    fun speak(
        c: Context,
        text: String,
        voiceId: String,
        style: VoiceStyle = VoiceStyle.BUDDY,
        tone: String? = null,
        alarm: Boolean = false,
        onDone: (() -> Unit)? = null
    ) {
        val app = c.applicationContext
        val clean = text.replace(Regex("[*#_`]"), "").trim()
        val done = AtomicBoolean(false)
        active.incrementAndGet()
        val finish: () -> Unit = {
            if (done.compareAndSet(false, true)) {
                active.decrementAndGet()
                main.post { onDone?.invoke() }
            }
        }
        if (clean.isEmpty()) { finish(); return }
        main.postDelayed({ finish() }, 25_000L + clean.length * 120L)   // safety net

        val deviceSpeak: () -> Unit = { main.post { device(app).speak(clean, style, alarm) { finish() } } }
        val aiOn = voiceId.startsWith("ai:") && Prefs.geminiKey(app).isNotBlank() && Prefs.getBool(app, "ai_voice_on", true)
        if (!aiOn) { deviceSpeak(); return }

        Thread {
            try {
                val pcm = GeminiTts.synthesize(app, clean, voiceId.removePrefix("ai:"), tone)
                if (!done.get()) PcmPlayer.play(pcm, 24_000, alarm)
                finish()
            } catch (e: Exception) {
                if (!done.get()) deviceSpeak()
                Unit
            }
        }.start()
    }

    fun stop() {
        PcmPlayer.stop()
        device?.stop()
    }
}
