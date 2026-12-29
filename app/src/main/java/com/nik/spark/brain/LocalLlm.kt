package com.nik.spark.brain

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.nik.spark.core.Prefs
import com.nik.spark.core.ProblemLog
import com.nik.spark.models.Downloads
import java.io.File

/** SPARK's own brain: a small language model running fully on the phone (no internet). */
object LocalLlm {
    @Volatile private var llm: LlmInference? = null
    @Volatile private var loadedId: String? = null
    private val history = ArrayDeque<Pair<String, String>>()

    /** Which downloaded brain to use (prefers the one chosen in Settings). */
    fun activeId(c: Context): String? {
        val pref = Prefs.getString(c, "local_brain", "brain_qwen")
        return listOf(pref, "brain_qwen", "brain_gemma").firstOrNull { Downloads.isReady(c, it) }
    }

    fun isReady(c: Context) = activeId(c) != null

    fun reset() { runCatching { llm?.close() }; llm = null; loadedId = null }

    @Synchronized
    private fun engine(c: Context): LlmInference? {
        val id = activeId(c) ?: return null
        if (llm != null && loadedId == id) return llm
        reset()
        return try {
            val f = Downloads.dir(c, id).listFiles()?.firstOrNull { it.name.endsWith(".task") } ?: return null
            val opts = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(f.absolutePath)
                .setMaxTokens(1024)
                .build()
            LlmInference.createFromOptions(c.applicationContext, opts).also { llm = it; loadedId = id }
        } catch (t: Throwable) {
            ProblemLog.add("offline brain", t)
            null
        }
    }

    /** Warm up in the background so the first reply is fast. */
    fun preload(c: Context) { Thread { engine(c) }.start() }

    private fun system(c: Context): String {
        val name = Prefs.name(c)
        val mem = Prefs.getString(c, "memory").replace("\n", "; ").take(300).ifBlank { "nothing yet" }
        val style = if (Prefs.mode(c) == "JARVIS") "calm, polished and a little witty" else "warm, cheerful and friendly, like a best friend"
        return "You are $name's personal AI assistant on his phone. Be $style. " +
            "Reply in 1-3 short spoken sentences unless asked for a story or details. " +
            "Use plain words, no lists, no emojis, no markdown. Reply in the user's language. " +
            "Facts about $name: $mem"
    }

    private fun format(c: Context, user: String): String {
        val gemma = loadedId == "brain_gemma"
        val sb = StringBuilder()
        val turns = synchronized(history) { history.toList().takeLast(3) }
        if (gemma) {
            sb.append("<start_of_turn>user\n").append(system(c)).append("<end_of_turn>\n")
            turns.forEach { (u, a) -> sb.append("<start_of_turn>user\n$u<end_of_turn>\n<start_of_turn>model\n$a<end_of_turn>\n") }
            sb.append("<start_of_turn>user\n$user<end_of_turn>\n<start_of_turn>model\n")
        } else {
            sb.append("<|im_start|>system\n").append(system(c)).append("<|im_end|>\n")
            turns.forEach { (u, a) -> sb.append("<|im_start|>user\n$u<|im_end|>\n<|im_start|>assistant\n$a<|im_end|>\n") }
            sb.append("<|im_start|>user\n$user<|im_end|>\n<|im_start|>assistant\n")
        }
        return sb.toString()
    }

    /** Blocking; call from a background thread. Returns null if the offline brain isn't available. */
    fun ask(c: Context, user: String): String? {
        val e = engine(c) ?: return null
        return try {
            val raw = synchronized(this) { e.generateResponse(format(c, user.take(600))) }
            val reply = raw.replace(Regex("<\\|im_end\\|>.*", RegexOption.DOT_MATCHES_ALL), "")
                .replace("<end_of_turn>", "").replace(Regex("[*#_`]"), "").trim()
            synchronized(history) {
                history.addLast(user.take(200) to reply.take(400))
                while (history.size > 6) history.removeFirst()
            }
            reply.ifBlank { null }
        } catch (t: Throwable) {
            ProblemLog.add("offline brain", t)
            null
        }
    }

    fun clear() = synchronized(history) { history.clear() }
}
