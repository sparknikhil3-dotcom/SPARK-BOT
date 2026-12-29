package com.nik.spark.voice

import com.nik.spark.reminders.ReminderType

/** The 30 natural Gemini voices. Ids are stored as "ai:<Name>"; "device" = phone's own TTS. */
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

    fun options(): List<Pair<String, String>> =
        all.map { "ai:" + it.name to it.name + " · " + it.vibe } + (DEVICE to "Phone voice (works offline)")

    fun defaultFor(type: ReminderType): String = when (type) {
        ReminderType.PUNCH_IN, ReminderType.PUNCH_OUT -> "ai:Charon"
        ReminderType.WATER, ReminderType.EYE_BREAK, ReminderType.POSTURE -> "ai:Puck"
        ReminderType.WAKE_UP -> "ai:Aoede"
        ReminderType.MEDICINE -> "ai:Sulafat"
        ReminderType.BRIEFING -> "ai:Kore"
        ReminderType.MEAL -> "ai:Leda"
        ReminderType.CUSTOM -> "ai:Zephyr"
    }

    /** Speaking style hint sent to Gemini TTS. */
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
