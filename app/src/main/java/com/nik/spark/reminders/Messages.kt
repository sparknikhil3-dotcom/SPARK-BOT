package com.nik.spark.reminders

import android.content.Context
import com.nik.spark.briefing.DailyBriefing
import com.nik.spark.core.Prefs
import com.nik.spark.voice.AiVoices
import com.nik.spark.voice.VoiceStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Builds the spoken sentence for a reminder, rotating wording so it never sounds robotic. */
object Messages {
    fun build(c: Context, type: ReminderType, text: String): String {
        if (type == ReminderType.BRIEFING) return DailyBriefing.compose(c)
        val glasses = Prefs.glasses(c)
        val time = SimpleDateFormat("h:mm a", Locale.US).format(Date())
        return type.lines.random()
            .replace("{name}", Prefs.name(c))
            .replace("{glasses}", glasses.toString())
            .replace("{goal}", Prefs.waterGoal(c).toString())
            .replace("{next}", (glasses + 1).toString())
            .replace("{time}", time)
            .replace("{text}", text)
            .trim()
    }

    fun style(c: Context, type: ReminderType): VoiceStyle =
        runCatching { VoiceStyle.valueOf(Prefs.voiceFor(c, type.name, type.defaultVoice.name)) }
            .getOrDefault(type.defaultVoice)

    /** Voice id for this reminder: "ai:<Name>" or "device". */
    fun voiceId(c: Context, type: ReminderType): String =
        Prefs.getString(c, "rvoice_" + type.name).ifBlank { AiVoices.defaultFor(type) }

    fun setVoiceId(c: Context, type: ReminderType, id: String) = Prefs.putString(c, "rvoice_" + type.name, id)
}
