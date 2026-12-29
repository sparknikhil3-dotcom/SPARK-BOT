package com.nik.spark.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.nik.spark.core.Net
import com.nik.spark.core.Prefs
import com.nik.spark.core.ProblemLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * All speech goes through here, one sentence at a time, so SPARK starts talking quickly and can be
 * interrupted between (and during) sentences. Voices: "kokoro:<n>" (offline human), "ai:<Name>" (Gemini,
 * online) or "device" (phone voice). Respects the 🔊 sound toggle.
 */
object Speaker {
    private val main = Handler(Looper.getMainLooper())
    private val queue = Executors.newSingleThreadExecutor()
    private val synthPool = Executors.newSingleThreadExecutor()
    private val gen = AtomicInteger(0)
    private val active = AtomicInteger(0)
    private var device: SparkVoice? = null

    @Volatile private var remaining: List<String> = emptyList()
    @Volatile private var remainingVoice: String = "device"

    val isSpeaking: Boolean get() = active.get() > 0
    fun hasRemaining() = remaining.isNotEmpty()
    fun clearRemaining() { remaining = emptyList() }

    private fun device(c: Context): SparkVoice = device ?: SparkVoice(c.applicationContext).also { device = it }

    /** Main thread. May be empty until the phone's TTS engine is ready. */
    fun deviceVoices(c: Context): List<String> = device(c).voiceNames()

    fun speak(
        c: Context,
        text: String,
        voiceId: String,
        style: VoiceStyle = VoiceStyle.BUDDY,
        tone: String? = null,
        alarm: Boolean = false,
        reminder: Boolean = false,
        onDone: ((Boolean) -> Unit)? = null
    ) {
        val app = c.applicationContext
        val myGen = gen.get()
        queue.execute {
            var interrupted = false
            active.incrementAndGet()
            try {
                val soundOn = Prefs.soundOn(app)
                val muted = if (reminder) !soundOn && Prefs.muteReminders(app) else !soundOn
                val clean = text.replace(Regex("[*#_`]"), "").trim()
                if (!muted && clean.isNotEmpty() && gen.get() == myGen) {
                    interrupted = run(app, split(clean), voiceId, style, tone, alarm, myGen)
                } else if (gen.get() != myGen) interrupted = true
            } catch (t: Throwable) {
                ProblemLog.add("speech", t)
            } finally {
                active.decrementAndGet()
                val i = interrupted
                main.post { onDone?.invoke(i) }
            }
        }
    }

    /** Speak what was left when SPARK was interrupted (e.g. "continue the story"). */
    fun resume(c: Context, onDone: ((Boolean) -> Unit)? = null): Boolean {
        val rest = remaining
        if (rest.isEmpty()) return false
        remaining = emptyList()
        speak(c, rest.joinToString(" "), remainingVoice, VoiceStyle.NARRATOR, onDone = onDone)
        return true
    }

    /** Stops now. With keepRemaining, the unspoken part can be resumed later. */
    fun stop(keepRemaining: Boolean = false) {
        if (!keepRemaining) remaining = emptyList()
        gen.incrementAndGet()
        PcmPlayer.stop()
        main.post { device?.stop() }
    }

    private fun resolve(c: Context, voiceId: String): String = when {
        voiceId.startsWith("ai:") && Prefs.getBool(c, "ai_voice_on", true) &&
            Prefs.geminiKey(c).isNotBlank() && Net.online(c) -> voiceId
        voiceId.startsWith("kokoro:") && KokoroTts.isReady(c) -> voiceId
        voiceId.startsWith("ai:") && KokoroTts.isReady(c) -> "kokoro:" + (if (Prefs.getString(c, "fallback_male") == "1") 16 else 3)
        else -> "device"
    }

    /** Returns true if interrupted. */
    private fun run(c: Context, sentences: List<String>, voiceId: String, style: VoiceStyle, tone: String?, alarm: Boolean, myGen: Int): Boolean {
        val short = sentences.sumOf { it.length } < 50 && Prefs.getBool(c, "fast_short", false)
        val v = if (short) "device" else resolve(c, voiceId)
        if (v == "device") return deviceSpeak(c, sentences.joinToString(" "), style, alarm, myGen)
        if (v.startsWith("kokoro:")) return runKokoro(c, sentences, v, style, alarm, myGen)
        val telugu = { s: String -> s.any { it in '\u0C00'..'\u0C7F' } }

        fun synth(s: String): Pair<ByteArray, Int>? = try {
            when {
                v.startsWith("ai:") -> GeminiTts.synthesize(c, s, v.removePrefix("ai:"), tone) to 24_000
                telugu(s) -> null                                       // Kokoro has no Telugu: phone voice
                else -> KokoroTts.synth(c, s, v.removePrefix("kokoro:").toIntOrNull() ?: 3,
                    if (style == VoiceStyle.NARRATOR) 0.95f else 1.0f)
            }
        } catch (e: Exception) { ProblemLog.add("voice", e); null }

        val futures = ArrayList<Future<Pair<ByteArray, Int>?>>()
        sentences.forEach { s -> futures.add(synthPool.submit<Pair<ByteArray, Int>?> { if (gen.get() == myGen) synth(s) else null }) }
        for (i in sentences.indices) {
            if (gen.get() != myGen) { keep(sentences, i, v); futures.forEach { it.cancel(true) }; return true }
            val audio = try { futures[i].get(60, TimeUnit.SECONDS) } catch (e: Exception) { null }
            if (gen.get() != myGen) { keep(sentences, i, v); return true }
            if (audio == null) {
                if (deviceSpeak(c, sentences[i], style, alarm, myGen)) { keep(sentences, i + 1, v); return true }
                continue
            }
            PcmPlayer.play(audio.first, audio.second, alarm)
        }
        return gen.get() != myGen
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Short phrases (reminders, "Torch on", greetings) are saved so they play instantly next time. */
    private fun cacheFile(c: Context, v: String, speed: Float, text: String): File? {
        if (text.length > 120) return null
        val dir = File(c.cacheDir, "kvoice").apply { mkdirs() }
        return File(dir, md5("$v|$speed|$text") + ".pcm")
    }

    private fun runKokoro(c: Context, sentences: List<String>, v: String, style: VoiceStyle, alarm: Boolean, myGen: Int): Boolean {
        val sid = v.removePrefix("kokoro:").toIntOrNull() ?: 3
        val speed = if (style == VoiceStyle.NARRATOR) 0.95f else 1.0f
        val rate = KokoroTts.rate(c) ?: return deviceSpeak(c, sentences.joinToString(" "), style, alarm, myGen)
        val s = PcmPlayer.Stream(rate, alarm)
        try {
            for (i in sentences.indices) {
                if (gen.get() != myGen) { keep(sentences, i, v); return true }
                val text = sentences[i]
                if (text.any { it in '\u0C00'..'\u0C7F' }) {          // Telugu: phone voice
                    s.drain()
                    if (deviceSpeak(c, text, style, alarm, myGen)) { keep(sentences, i + 1, v); return true }
                    continue
                }
                val cf = cacheFile(c, v, speed, text)
                if (cf != null && cf.exists() && cf.length() > 0) {
                    if (!s.write(cf.readBytes())) { keep(sentences, i, v); return true }
                    continue
                }
                val collected = if (cf != null) ByteArrayOutputStream() else null
                val ok = KokoroTts.stream(c, text, sid, speed) { chunk ->
                    collected?.write(chunk)
                    gen.get() == myGen && s.write(chunk)
                }
                if (gen.get() != myGen) { keep(sentences, i, v); return true }
                if (!ok) {
                    s.drain()
                    if (deviceSpeak(c, text, style, alarm, myGen)) { keep(sentences, i + 1, v); return true }
                    continue
                }
                if (cf != null && collected != null) runCatching { cf.writeBytes(collected.toByteArray()) }
            }
            s.drain()
        } finally {
            s.close()
        }
        return gen.get() != myGen
    }

    private fun keep(s: List<String>, from: Int, voice: String) {
        if (s.size >= 3 && from < s.size) { remaining = s.drop(from); remainingVoice = voice }
    }

    private fun deviceSpeak(c: Context, text: String, style: VoiceStyle, alarm: Boolean, myGen: Int): Boolean {
        val latch = CountDownLatch(1)
        main.post { device(c).speak(text, style, alarm) { latch.countDown() } }
        val deadline = System.currentTimeMillis() + 30_000L + text.length * 120L
        while (!latch.await(150, TimeUnit.MILLISECONDS)) {
            if (gen.get() != myGen) { main.post { device?.stop() }; return true }
            if (System.currentTimeMillis() > deadline) return false
        }
        return false
    }

    /** Short sentences so the first one is ready in about a second. */
    fun split(t: String): List<String> {
        val raw = t.split(Regex("(?<=[.!?।])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        var cur = ""
        for (s in raw) {
            cur = if (cur.isEmpty()) s else "$cur $s"
            if (cur.length >= 40) { out.addAll(chop(cur)); cur = "" }
        }
        if (cur.isNotEmpty()) out.addAll(chop(cur))
        // Very short first piece so SPARK starts talking almost immediately
        val first = out.firstOrNull()
        if (first != null && first.length > 70) {
            val cut = first.indexOfAny(charArrayOf(',', ';', ':'))
            if (cut in 12..70) { out[0] = first.substring(0, cut + 1); out.add(1, first.substring(cut + 1).trim()) }
        }
        return out.filter { it.isNotBlank() }
    }

    private fun chop(s: String): List<String> {
        if (s.length <= 240) return listOf(s)
        val out = ArrayList<String>()
        var cur = StringBuilder()
        for (part in s.split(Regex("(?<=[,;:])\\s+"))) {
            if (cur.length + part.length > 220 && cur.isNotEmpty()) { out.add(cur.toString()); cur = StringBuilder() }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(part)
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }
}
