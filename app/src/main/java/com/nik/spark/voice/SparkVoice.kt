package com.nik.spark.voice

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.nik.spark.core.Prefs
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The phone's own text-to-speech. Picks Telugu / Hindi / English automatically from the text. */
class SparkVoice(context: Context, private val onReady: (() -> Unit)? = null) : TextToSpeech.OnInitListener {

    private class Job(val text: String, val style: VoiceStyle, val alarm: Boolean, val onDone: (() -> Unit)?)

    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val tts = TextToSpeech(app, this)
    @Volatile private var ready = false
    @Volatile private var failed = false
    private val pending = mutableListOf<Job>()
    private val callbacks = ConcurrentHashMap<String, () -> Unit>()

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            failed = true
            pending.forEach { j -> j.onDone?.let { cb -> main.post { cb() } } }
            pending.clear()
            return
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { finish(utteranceId) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finish(utteranceId) }
            override fun onError(utteranceId: String?, errorCode: Int) { finish(utteranceId) }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { finish(utteranceId) }
        })
        ready = true
        pending.forEach { speakNow(it) }
        pending.clear()
        onReady?.let { cb -> main.post { cb() } }
    }

    private fun finish(id: String?) {
        if (id == null) return
        callbacks.remove(id)?.let { cb -> main.post { cb() } }
    }

    fun speak(text: String, style: VoiceStyle = VoiceStyle.BUDDY, alarm: Boolean = false, onDone: (() -> Unit)? = null) {
        val job = Job(text, style, alarm, onDone)
        when {
            failed -> onDone?.let { cb -> main.post { cb() } }
            !ready -> pending.add(job)
            else -> speakNow(job)
        }
    }

    fun voiceNames(): List<String> = if (!ready) emptyList() else runCatching {
        tts.voices.orEmpty()
            .filter { it.locale.language in setOf("en", "te", "hi") }
            .sortedWith(compareBy({ it.locale.language }, { it.name }))
            .map { it.name }
    }.getOrDefault(emptyList())

    private fun localeFor(t: String): Locale = when {
        t.any { it in '\u0C00'..'\u0C7F' } -> Locale("te", "IN")
        t.any { it in '\u0900'..'\u097F' } -> Locale("hi", "IN")
        else -> Locale("en", "IN")
    }

    private fun applyVoice(text: String) {
        val loc = localeFor(text)
        val pref = Prefs.deviceVoice(app)
        val v = if (pref.isBlank()) null else runCatching { tts.voices?.firstOrNull { it.name == pref } }.getOrNull()
        if (v != null && v.locale.language == loc.language) { tts.setVoice(v); return }
        if (tts.isLanguageAvailable(loc) >= TextToSpeech.LANG_AVAILABLE) tts.setLanguage(loc) else tts.setLanguage(Locale.US)
    }

    private fun speakNow(j: Job) {
        runCatching { applyVoice(j.text) }
        tts.setPitch(j.style.pitch)
        tts.setSpeechRate(j.style.rate)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(if (j.alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        val id = UUID.randomUUID().toString()
        j.onDone?.let { callbacks[id] = it }
        tts.speak(j.text, TextToSpeech.QUEUE_ADD, null, id)
    }

    fun stop() { tts.stop() }
    fun shutdown() { tts.stop(); tts.shutdown() }
}
