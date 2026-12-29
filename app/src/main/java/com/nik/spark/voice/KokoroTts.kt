package com.nik.spark.voice

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.nik.spark.core.ProblemLog
import com.nik.spark.models.Downloads
import java.io.File

/** Offline human voices (Kokoro via sherpa-onnx). Voice ids are "kokoro:<speaker number>". */
object KokoroTts {
    data class V(val sid: Int, val name: String, val vibe: String)

    val voices = listOf(
        V(3, "Heart", "Sweet, warm female ⭐"),
        V(2, "Bella", "Bright, cheerful female"),
        V(6, "Nicole", "Soft, calm female"),
        V(9, "Sarah", "Friendly female"),
        V(22, "Isabella", "Elegant British female"),
        V(21, "Emma", "Gentle British female"),
        V(16, "Michael", "Warm, friendly male ⭐"),
        V(15, "Liam", "Casual male"),
        V(11, "Adam", "Deep male"),
        V(26, "George", "Smooth British male (JARVIS feel)"),
        V(24, "Daniel", "Calm British male"),
        V(31, "Alpha", "Hindi female"),
        V(32, "Beta", "Hindi female, soft"),
        V(33, "Omega", "Hindi male"),
        V(34, "Psi", "Hindi male, friendly")
    )

    @Volatile private var tts: OfflineTts? = null
    @Volatile private var failed = false

    fun isReady(c: Context) = Downloads.isReady(c, "voices") && !failed

    fun reset() { tts?.release(); tts = null; failed = false }

    @Synchronized
    private fun engine(c: Context): OfflineTts? {
        tts?.let { return it }
        if (failed || !Downloads.isReady(c, "voices")) return null
        return try {
            val root = Downloads.dir(c, "voices")
            val d = root.walkTopDown().maxDepth(3).firstOrNull { it.isDirectory && File(it, "voices.bin").exists() }
                ?: throw IllegalStateException("voices.bin not found")
            val model = d.listFiles()?.filter { it.name.endsWith(".onnx") }?.minByOrNull { if (it.name.contains("int8")) 0 else 1 }
                ?: throw IllegalStateException("model .onnx not found")
            val lex = listOf("lexicon-us-en.txt", "lexicon-zh.txt").map { File(d, it) }.filter { it.exists() }
                .joinToString(",") { it.absolutePath }
            val dict = File(d, "dict").takeIf { it.isDirectory }?.absolutePath ?: ""
            val cfg = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    kokoro = OfflineTtsKokoroModelConfig(
                        model = model.absolutePath,
                        voices = File(d, "voices.bin").absolutePath,
                        tokens = File(d, "tokens.txt").absolutePath,
                        dataDir = File(d, "espeak-ng-data").absolutePath,
                        lexicon = lex,
                        dictDir = dict
                    ),
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                )
            )
            OfflineTts(null, cfg).also { tts = it }
        } catch (e: Throwable) {
            failed = true
            ProblemLog.add("offline voice", e)
            null
        }
    }

    /** Load the voice engine in the background so the first reply isn't slow. */
    fun preload(c: Context) { Thread { engine(c) }.start() }

    fun rate(c: Context): Int? = engine(c)?.sampleRate()

    private fun toPcm(samples: FloatArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        var j = 0
        for (s in samples) {
            val v = (s.coerceIn(-1f, 1f) * 32767).toInt()
            out[j++] = (v and 0xff).toByte()
            out[j++] = ((v shr 8) and 0xff).toByte()
        }
        return out
    }

    /** Returns 16-bit mono PCM and its sample rate, or null if offline voices aren't available. */
    fun synth(c: Context, text: String, sid: Int, speed: Float = 1.0f): Pair<ByteArray, Int>? {
        val e = engine(c) ?: return null
        return try {
            val a = synchronized(this) { e.generate(text, sid, speed) }
            toPcm(a.samples) to a.sampleRate
        } catch (t: Throwable) {
            ProblemLog.add("offline voice", t)
            null
        }
    }

    /** Streams audio as it is generated. onChunk returns false to stop. Returns false on failure. */
    fun stream(c: Context, text: String, sid: Int, speed: Float, onChunk: (ByteArray) -> Boolean): Boolean {
        val e = engine(c) ?: return false
        return try {
            synchronized(this) {
                e.generateWithCallback(text, sid, speed) { samples -> if (onChunk(toPcm(samples))) 1 else 0 }
            }
            true
        } catch (t: Throwable) {
            ProblemLog.add("offline voice", t)
            false
        }
    }

    fun label(id: String): String {
        val sid = id.removePrefix("kokoro:").toIntOrNull() ?: return id
        return voices.firstOrNull { it.sid == sid }?.let { it.name + " · " + it.vibe } ?: "Voice $sid"
    }
}
