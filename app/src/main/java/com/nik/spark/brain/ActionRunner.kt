package com.nik.spark.brain

import android.content.Context
import com.nik.spark.core.Prefs
import com.nik.spark.device.CallHelper
import com.nik.spark.device.MusicHelper
import com.nik.spark.device.SosManager
import com.nik.spark.device.TorchController
import com.nik.spark.reminders.ReminderActions
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.reminders.ReminderType
import com.nik.spark.work.PunchManager
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Carries out the actions Gemini decided on. Returns extra words to say (e.g. problems) and whether SOS is on. */
object ActionRunner {
    data class Outcome(val extra: String, val alert: Boolean)

    private fun kind(k: String): ReminderType? = when (k.lowercase()) {
        "water" -> ReminderType.WATER
        "punch_in" -> ReminderType.PUNCH_IN
        "punch_out" -> ReminderType.PUNCH_OUT
        "medicine" -> ReminderType.MEDICINE
        "meal", "lunch", "dinner", "breakfast" -> ReminderType.MEAL
        "eye_break" -> ReminderType.EYE_BREAK
        "stretch", "posture" -> ReminderType.POSTURE
        "briefing" -> ReminderType.BRIEFING
        "wake_up", "alarm" -> ReminderType.WAKE_UP
        "custom" -> ReminderType.CUSTOM
        else -> null
    }

    fun run(c: Context, actions: JSONArray, locked: Boolean): Outcome {
        val extra = mutableListOf<String>()
        var alert = false
        for (i in 0 until actions.length()) {
            val a = actions.optJSONObject(i) ?: continue
            try {
                when (a.optString("type")) {
                    "torch" -> {
                        val ok = when (a.optString("state", "toggle")) {
                            "on" -> TorchController.set(c, true)
                            "off" -> TorchController.set(c, false)
                            else -> TorchController.toggle(c)
                        }
                        if (!ok) extra.add("I couldn't control the flashlight on this phone.")
                        Unit
                    }
                    "call" -> {
                        val who = a.optString("name")
                        val m = CallHelper.find(c, who)
                        when {
                            m == null -> extra.add("I couldn't find $who in your contacts.")
                            locked && !m.trusted -> extra.add("${m.name} isn't a trusted contact, so please unlock your phone to call.")
                            !CallHelper.call(c, m.number) -> extra.add("I need phone permission to call. Open SPARK to allow it.")
                            else -> false
                        }
                        Unit
                    }
                    "music" -> when (a.optString("cmd")) {
                        "pause" -> MusicHelper.pause(c)
                        "next" -> MusicHelper.next(c)
                        "previous" -> MusicHelper.previous(c)
                        "louder" -> MusicHelper.louder(c)
                        "softer" -> MusicHelper.softer(c)
                        else -> MusicHelper.play(c)
                    }
                    "alarm" -> ReminderScheduler.once(c, ReminderType.WAKE_UP,
                        ReminderScheduler.nextAt(a.optInt("hour").coerceIn(0, 23), a.optInt("minute").coerceIn(0, 59)), "")
                    "remind_in" -> ReminderScheduler.once(c, ReminderType.CUSTOM,
                        System.currentTimeMillis() + a.optInt("minutes", 10).coerceAtLeast(1) * 60_000L,
                        a.optString("text").ifBlank { "this is your reminder" })
                    "daily_reminder" -> {
                        val t = kind(a.optString("kind")) ?: ReminderType.CUSTOM
                        val text = a.optString("text").ifBlank { if (t == ReminderType.MEAL) "lunch" else "" }
                        ReminderScheduler.daily(c, t, a.optInt("hour").coerceIn(0, 23), a.optInt("minute").coerceIn(0, 59), text)
                    }
                    "water_series" -> ReminderScheduler.series(c, ReminderType.WATER,
                        a.optInt("every_min", 60).coerceIn(15, 240), a.optInt("start_hour", 9).coerceIn(0, 23), a.optInt("end_hour", 21).coerceIn(0, 23))
                    "cancel_reminder" -> {
                        val t = kind(a.optString("kind"))
                        ReminderScheduler.all(c).filter { t == null || it.type == t }.forEach { ReminderScheduler.cancel(c, it.code) }
                    }
                    "water_done" -> { Prefs.addGlass(c); ReminderActions.dismiss(c, ReminderType.WATER.code) }
                    "punch" -> PunchManager.punch(c, if (a.optString("dir") == "out") "OUT" else "IN")
                    "sos" -> { SosManager.trigger(c); alert = true }
                    "stop" -> { if (SosManager.active) SosManager.stop(c); TorchController.stopBlink() }
                    "note" -> Prefs.append(c, "notes", SimpleDateFormat("d MMM h:mm a", Locale.US).format(Date()) + " - " + a.optString("text"))
                    "remember" -> a.optString("fact").takeIf { it.isNotBlank() }?.let { Prefs.append(c, "memory", it) }
                }
            } catch (e: Exception) {
                extra.add("Something went wrong with one action.")
            }
        }
        return Outcome(extra.joinToString(" "), alert)
    }
}
