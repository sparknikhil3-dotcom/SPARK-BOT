package com.nik.spark.brain

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.nik.spark.core.Prefs
import com.nik.spark.voice.VoiceStyle
import com.nik.spark.voice.VoskModels

/**
 * Routes every request: quick device commands run instantly on the phone (even offline);
 * everything else goes to Gemini, which understands any language and decides the actions.
 * Without internet or a key, SPARK falls back to its offline commands.
 */
class SparkBrain(context: Context) {
    data class Out(
        val heard: String,
        val reply: String,
        val alert: Boolean = false,
        val followUp: Boolean = false,
        val style: VoiceStyle = VoiceStyle.BUDDY
    )

    private val c = context.applicationContext
    private val local = CommandExecutor(c)
    private val main = Handler(Looper.getMainLooper())
    private val quick = setOf<Cmd>(Cmd.TorchOn, Cmd.TorchOff, Cmd.TorchToggle, Cmd.Stop)

    private fun hasKey() = Prefs.geminiKey(c).isNotBlank()
    private fun name() = Prefs.name(c)

    fun handleText(text: String, locked: Boolean, cb: (Out) -> Unit) {
        Thread { val o = processText(text, locked); main.post { cb(o) } }.start()
    }

    fun handleAudio(pcm: ByteArray, locked: Boolean, cb: (Out) -> Unit) {
        Thread { val o = processAudio(pcm, locked); main.post { cb(o) } }.start()
    }

    private fun processText(text: String, locked: Boolean): Out {
        val cmd = IntentParser.parse(text)
        if (cmd in quick) return fromLocal(text, local.run(cmd, locked))
        if (hasKey()) {
            try { return ai(text, null, locked) } catch (e: Exception) {
                val off = offline(text, locked)
                return off.copy(reply = off.reply + " (AI brain offline: ${e.message})")
            }
        }
        return offline(text, locked)
    }

    private fun processAudio(pcm: ByteArray, locked: Boolean): Out {
        val quickText = VoskModels.transcribe(c, pcm)
        val qc = if (quickText.isNotBlank()) IntentParser.parse(quickText) else null
        if (qc != null && qc in quick) return fromLocal(quickText, local.run(qc, locked))
        if (hasKey()) {
            try { return ai(null, pcm, locked) } catch (e: Exception) {
                if (quickText.isBlank()) return Out("", "I couldn't reach my AI brain, ${name()}. Please check the internet.")
            }
        }
        if (quickText.isBlank()) return Out("", "Sorry ${name()}, I didn't catch that.")
        return offline(quickText, locked)
    }

    private fun ai(text: String?, pcm: ByteArray?, locked: Boolean): Out {
        val r = GeminiBrain.assist(c, text, pcm, locked)
        val o = ActionRunner.run(c, r.actions, locked)
        val reply = listOf(r.reply, o.extra).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Done." }
        return Out(r.heard.ifBlank { text ?: "" }, reply, o.alert, r.followUp)
    }

    private fun offline(text: String, locked: Boolean): Out {
        var result: CommandExecutor.Reply? = null
        local.handle(text, locked) { result = it }
        val r = result ?: CommandExecutor.Reply("Sorry, I didn't get that.")
        return fromLocal(text, r)
    }

    private fun fromLocal(heard: String, r: CommandExecutor.Reply) = Out(heard, r.text, r.alert, r.followUp, r.style)
}
