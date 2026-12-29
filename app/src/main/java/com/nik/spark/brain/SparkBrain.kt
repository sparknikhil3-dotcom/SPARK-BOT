package com.nik.spark.brain

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.nik.spark.core.Net
import com.nik.spark.core.Prefs
import com.nik.spark.core.ProblemLog
import com.nik.spark.creator.StoryTeller
import com.nik.spark.voice.Speaker
import com.nik.spark.voice.VoiceStyle

/**
 * SPARK's thinking, offline first:
 *  1. Phone commands (torch, calls, music, alarms, reminders, punch, SOS…) run instantly on the phone,
 *     even several in one sentence ("torch on and tell me a story").
 *  2. Conversation goes to SPARK's own offline brain (small LLM on the phone).
 *  3. Gemini (online) is used when you choose "online first", for Telugu/Hindi speech, or when the
 *     offline brain isn't downloaded yet.
 */
class SparkBrain(context: Context) {
    data class Out(
        val heard: String,
        val reply: String,
        val alert: Boolean = false,
        val followUp: Boolean = false,
        val style: VoiceStyle = VoiceStyle.BUDDY,
        val resume: Boolean = false
    )

    private val c = context.applicationContext
    private val local = CommandExecutor(c)
    private val main = Handler(Looper.getMainLooper())

    private fun name() = Prefs.name(c)
    private fun geminiOk() = Prefs.geminiKey(c).isNotBlank() && Net.online(c)

    fun handleText(text: String, locked: Boolean, cb: (Out) -> Unit) {
        Thread { val o = safe { process(text, null, locked) }; main.post { cb(o) } }.start()
    }

    /** heard = offline transcript (may be blank or inaccurate for Telugu/Hindi). */
    fun handleAudio(pcm: ByteArray, heard: String, locked: Boolean, cb: (Out) -> Unit) {
        Thread { val o = safe { process(heard, pcm, locked) }; main.post { cb(o) } }.start()
    }

    private fun safe(f: () -> Out): Out = try { f() } catch (t: Throwable) {
        ProblemLog.add("brain", t)
        Out("", "Sorry ${name()}, something went wrong. I've noted it in the problem log.")
    }

    private val resumeRx = Regex("^(yes|yeah|yep|ok|okay|sure|continue|go on|carry on|resume|haan|avunu|continue the story|keep going)\\b.*")
    private val noRx = Regex("^(no|nope|nah|leave it|vaddu|nahi)\\b.*")

    private fun process(textIn: String, pcm: ByteArray?, locked: Boolean): Out {
        val text = IntentParser.stripWake(textIn).trim()
        val norm = IntentParser.normalize(text)

        if (Speaker.hasRemaining()) {
            if (resumeRx.matches(norm)) return Out(text, "", resume = true)
            if (noRx.matches(norm)) { Speaker.clearRemaining(); return Out(text, "Okay.") }
        }
        if (local.awaitingCallName && text.isNotBlank()) return fromLocal(text, runLocal(text, locked))

        // 1) Phone commands, possibly several in one sentence
        val deviceReplies = ArrayList<CommandExecutor.Reply>()
        val rest = ArrayList<String>()
        if (text.isNotBlank()) {
            for (part in text.split(SPLIT).map { it.trim() }.filter { it.isNotEmpty() }) {
                val cmd = IntentParser.parse(part)
                if (isDevice(cmd)) deviceReplies.add(local.run(cmd, locked)) else rest.add(part)
            }
        }
        val devText = deviceReplies.joinToString(" ") { it.text }
        val alert = deviceReplies.any { it.alert }
        val follow = deviceReplies.any { it.followUp }
        if (rest.isEmpty() && deviceReplies.isNotEmpty()) {
            return Out(text, devText, alert, follow, deviceReplies.first().style)
        }
        val restText = rest.joinToString(" and ")

        // Nothing understood offline: Telugu/Hindi speech or unclear words
        if (text.isBlank() && pcm != null) {
            return if (geminiOk()) gemini(null, pcm, locked)
            else Out("", "Sorry ${name()}, I didn't catch that. Could you say it again?", followUp = true)
        }

        // 2) Thinking
        val useAudio = pcm != null && deviceReplies.isEmpty() && Prefs.getBool(c, "gemini_speech", true) && geminiOk()
        val online = Prefs.brainMode(c) == "ONLINE_FIRST" && geminiOk()
        val answer: Out = when {
            useAudio || online -> try { gemini(if (useAudio) null else restText, if (useAudio) pcm else null, locked) }
                                  catch (e: Exception) { ProblemLog.add("gemini", e); offline(restText) ?: fallback(restText, locked) }
            else -> offline(restText) ?: (if (geminiOk()) runCatching { gemini(restText, null, locked) }.getOrNull() else null)
                ?: fallback(restText, locked)
        }
        val reply = listOf(devText, answer.reply).filter { it.isNotBlank() }.joinToString(" ")
        return answer.copy(heard = answer.heard.ifBlank { text }, reply = reply, alert = alert || answer.alert)
    }

    private fun offline(q: String): Out? {
        val r = LocalLlm.ask(c, q) ?: return null
        val story = q.contains("story", true) || q.contains("katha", true) || q.contains("kahani", true)
        return Out(q, r, style = if (story) VoiceStyle.NARRATOR else VoiceStyle.BUDDY)
    }

    private fun gemini(text: String?, pcm: ByteArray?, locked: Boolean): Out {
        val r = GeminiBrain.assist(c, text, pcm, locked)
        val o = ActionRunner.run(c, r.actions, locked)
        val reply = listOf(r.reply, o.extra).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Done." }
        return Out(r.heard.ifBlank { text ?: "" }, reply, o.alert, r.followUp)
    }

    /** No offline brain and no internet: SPARK's built-in skills. */
    private fun fallback(q: String, locked: Boolean): Out {
        val cmd = IntentParser.parse(q)
        if (cmd is Cmd.Story) return Out(q, StoryTeller.tell(cmd.genre), style = VoiceStyle.NARRATOR)
        if (cmd !is Cmd.Chat) return fromLocal(q, local.run(cmd, locked))
        return Out(q, "I can do phone commands right now, ${name()}. Download my offline brain in Downloads and I can chat about anything, even without internet.")
    }

    private fun runLocal(text: String, locked: Boolean): CommandExecutor.Reply {
        var r: CommandExecutor.Reply? = null
        local.handle(text, locked) { r = it }
        return r ?: CommandExecutor.Reply("Sorry, I didn't get that.")
    }

    private fun fromLocal(heard: String, r: CommandExecutor.Reply) = Out(heard, r.text, r.alert, r.followUp, r.style)

    companion object {
        private val SPLIT = Regex("\\s+(?:and then|and also|and|then|also)\\s+|[,;]\\s*(?:then\\s+)?")

        fun isDevice(cmd: Cmd): Boolean = when (cmd) {
            is Cmd.Chat, is Cmd.Story -> false
            Cmd.Hello, Cmd.Joke, Cmd.Capabilities -> false
            else -> true
        }
    }
}
