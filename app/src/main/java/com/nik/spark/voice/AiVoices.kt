package com.nik.spark.voice

import com.nik.spark.reminders.ReminderType

/** Voice ids: "kokoro:<n>" offline human voices, "ai:<Name>" Gemini voices (online), "device" phone voice. */
object AiVoices {
    data class V(val name: String, val vibe: String)

    val all = listOf(
        V("Zephyr", "Bright"), V("Puck", "Upbeat"), V("Charon", "Informative"), V("Kore", "Firm"),
        V("Fenrir", "Excitable"), V("Leda", "Youthful"), V("Orus", "Firm"), V("Aoede", "Breezy"),
        V("Callirrhoe", "Easy-going"), V("Autonoe", "Bright"), V("Enceladus", "Breathy"), V("Iapetus", "Clear"),
        V("Umbriel", "Easy-going"), V("Algieba", "Smooth"), V("Despina", "Smooth"), V("Erinome", "Clear"),
        V("Algenib", "Gravelly"), V("Rasalgethi", "Informative"), V("Laomedeia", "Upbeat"), V("Achernar", "Soft"),
        V("Alnilam", "Firm"), V("Schedar", "Even"), V("Gacrux", "Mature"), V("Pulcherrima", "Forward"),
        V("Achird", "Friendly"), V("Zubenelgenubi", "Casual"), V("Vindemiatrix", "Gentle"), V("Sadachbia", "Lively"),
        V("Sadaltager", "Knowledgeable"), V("Sulafat", "Warm")
    )

    const val DEVICE = "device"
    const val HEART = "kokoro:3"
    const val MICHAEL = "kokoro:16"

    /** Offline voices first, then online Gemini voices, then the phone voice. */
    fun options(): List<Pair<String, String>> =
        KokoroTts.voices.map { "kokoro:" + it.sid to "🎧 " + it.name + " · " + it.vibe } +
            all.map { "ai:" + it.name to "☁️ " + it.name + " · " + it.vibe + " (online)" } +
            (DEVICE to "📱 Phone voice (Telugu works here)")

    fun label(id: String): String = options().firstOrNull { it.first == id }?.second ?: id

    fun defaultFor(type: ReminderType): String = when (type) {
        ReminderType.PUNCH_IN, ReminderType.PUNCH_OUT, ReminderType.BRIEFING -> MICHAEL
        else -> HEART
    }

    fun tone(type: ReminderType): String = when (type) {
        ReminderType.PUNCH_IN, ReminderType.PUNCH_OUT -> "Say clearly and confidently, like a smart AI assistant"
        ReminderType.WATER, ReminderType.EYE_BREAK, ReminderType.POSTURE -> "Say in a cheerful, friendly way"
        ReminderType.WAKE_UP -> "Say gently and warmly, like a calm morning wake-up"
        ReminderType.MEDICINE -> "Say softly and caringly"
        ReminderType.BRIEFING -> "Say like a confident, upbeat personal assistant"
        ReminderType.MEAL -> "Say in a friendly, caring way"
        ReminderType.CUSTOM -> "Say naturally and friendly"
    }
}
