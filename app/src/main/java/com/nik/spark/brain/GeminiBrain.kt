package com.nik.spark.brain

import android.content.Context
import android.util.Base64
import com.nik.spark.core.Prefs
import com.nik.spark.device.BatteryHelper
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.work.PunchManager
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Gemini as SPARK's brain: understands speech (any language), talks naturally and decides phone actions. */
object GeminiBrain {
    data class Result(val heard: String, val reply: String, val actions: JSONArray, val followUp: Boolean)

    private val history = ArrayDeque<Pair<String, String>>()

    fun clearHistory() = synchronized(history) { history.clear() }

    fun assist(c: Context, text: String?, pcm16k: ByteArray?, locked: Boolean): Result {
        val contents = JSONArray()
        synchronized(history) {
            history.forEach { (u, m) ->
                contents.put(msg("user", u))
                contents.put(msg("model", m))
            }
        }
        val parts = JSONArray()
        if (pcm16k != null) {
            parts.put(JSONObject().put("inlineData", JSONObject()
                .put("mimeType", "audio/wav")
                .put("data", Base64.encodeToString(wav(pcm16k), Base64.NO_WRAP))))
            parts.put(JSONObject().put("text", "The user's spoken request is in this audio. Put the exact words in \"heard\"."))
        } else {
            parts.put(JSONObject().put("text", text ?: ""))
        }
        contents.put(JSONObject().put("role", "user").put("parts", parts))

        val model = Prefs.geminiModel(c)
        val gen = JSONObject().put("responseMimeType", "application/json").put("temperature", 0.8)
        if (model.contains("2.5-flash")) gen.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system(c, locked)))))
            .put("contents", contents)
            .put("generationConfig", gen)

        val raw = GeminiHttp.text(GeminiHttp.post(c, model, body, 45_000))
            .trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val o = try { JSONObject(raw) } catch (e: Exception) { JSONObject().put("reply", raw) }
        val r = Result(
            o.optString("heard", text ?: "").trim(),
            o.optString("reply").trim(),
            o.optJSONArray("actions") ?: JSONArray(),
            o.optBoolean("follow_up", false)
        )
        synchronized(history) {
            history.addLast(r.heard.ifBlank { text ?: "(voice message)" } to o.toString())
            while (history.size > 10) history.removeFirst()
        }
        return r
    }

    private fun msg(role: String, text: String) =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun system(c: Context, locked: Boolean): String {
        val name = Prefs.name(c)
        val now = SimpleDateFormat("EEEE d MMMM yyyy, h:mm a", Locale.US).format(Date())
        val rems = ReminderScheduler.all(c).joinToString("; ") {
            it.type.label + (if (it.text.isNotBlank()) " (" + it.text + ")" else "") +
                " next " + SimpleDateFormat("EEE h:mm a", Locale.US).format(Date(it.at))
        }.ifBlank { "none" }
        val favs = Prefs.favourites(c).keys.joinToString(", ").ifBlank { "none set" }
        val memory = Prefs.getString(c, "memory").replace("\n", "; ").ifBlank { "nothing yet" }
        val persona = when (Prefs.mode(c)) {
            "JARVIS" -> "Speak like JARVIS: calm, polished, a little formal, quietly witty."
            else -> "Speak like a warm, witty best friend who is also a genius assistant."
        }
        return """
You are SPARK, $name's futuristic personal AI assistant on his Android phone. $persona
Be genuinely helpful and intelligent: answer any question, explain, plan, motivate, tell stories, chat casually.
Keep spoken replies short (1-3 sentences) unless the user asks for a story, explanation, plan or details.
Reply in the SAME language the user used (English, Telugu, Hindi, or a natural mix). Use $name's name now and then.
Replies are spoken aloud: no markdown, no lists with symbols, no emojis. Never say the word "Spark" in a reply.

Respond ONLY with JSON:
{"heard": "exact words the user said, in their language", "reply": "what SPARK says aloud", "actions": [ ... ], "follow_up": true or false}
follow_up = true only when you asked the user a question.

You can control the phone with actions (only when the user clearly wants it):
{"type":"torch","state":"on|off|toggle"}
{"type":"call","name":"contact name or number"}
{"type":"music","cmd":"play|pause|next|previous|louder|softer"}
{"type":"alarm","hour":0-23,"minute":0-59}
{"type":"remind_in","minutes":N,"text":"what to remind"}
{"type":"daily_reminder","kind":"water|punch_in|punch_out|medicine|meal|eye_break|stretch|briefing|wake_up","hour":H,"minute":M,"text":"optional detail"}
{"type":"water_series","every_min":60,"start_hour":9,"end_hour":21}
{"type":"cancel_reminder","kind":"water|punch_in|punch_out|medicine|meal|eye_break|stretch|briefing|wake_up|custom"}
{"type":"water_done"}
{"type":"punch","dir":"in|out"}
{"type":"sos"}   only for a real emergency or a clear request for emergency help
{"type":"stop"}  stop SOS siren / torch blinking
{"type":"note","text":"..."}
{"type":"remember","fact":"..."}  when the user shares a lasting fact or preference about himself
Never pretend an action happened without adding it. You cannot send WhatsApp messages or unlock the phone; say so kindly.
If a call is to someone not in trusted contacts while the phone is locked, it will be refused; still add the action.

Current context:
- Now: $now
- Phone locked: ${if (locked) "yes" else "no"}
- Battery: ${BatteryHelper.level(c)}%${if (BatteryHelper.isCharging(c)) " (charging)" else ""}
- Water today: ${Prefs.glasses(c)} of ${Prefs.waterGoal(c)} glasses
- Work: ${PunchManager.status(c)}
- Active reminders: $rems
- Trusted contacts: $favs
- What you remember about $name: $memory
""".trimIndent()
    }

    fun wav(pcm: ByteArray, rate: Int = 16000): ByteArray {
        val b = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()); b.putInt(36 + pcm.size); b.put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()); b.putInt(16); b.putShort(1.toShort()); b.putShort(1.toShort())
        b.putInt(rate); b.putInt(rate * 2); b.putShort(2.toShort()); b.putShort(16.toShort())
        b.put("data".toByteArray()); b.putInt(pcm.size); b.put(pcm)
        return b.array()
    }
}
