package com.nik.spark.reminders

import com.nik.spark.voice.VoiceStyle

enum class ReminderType(
    val code: Int,
    val label: String,
    val defaultVoice: VoiceStyle,
    val nags: Boolean,
    val lines: List<String>
) {
    PUNCH_IN(1001, "Punch in", VoiceStyle.SMOOTH_AI, true, listOf(
        "Hey {name}, make punch in.",
        "{name}, it's time to punch in. Have a great shift.",
        "Good to see you at work, {name}. Don't forget to punch in.")),
    PUNCH_OUT(1002, "Punch out", VoiceStyle.SMOOTH_AI, true, listOf(
        "Hey {name}, shift is over. Make punch out.",
        "{name}, time to punch out. Well done today.")),
    WATER(1003, "Water", VoiceStyle.BUDDY, false, listOf(
        "Hey {name}, it's time to drink water. You've had {glasses} of {goal} glasses today.",
        "{name}, hydration check! Grab some water.",
        "Water break, {name}! Glass number {next} is waiting.")),
    WAKE_UP(1004, "Wake-up alarm", VoiceStyle.CALM, true, listOf(
        "Good morning {name}, it's {time}. Time to wake up.",
        "Rise and shine, {name}. It's {time}.")),
    MEDICINE(1005, "Medicine", VoiceStyle.SOFT, true, listOf(
        "Hey {name}, time for your medicine. {text}",
        "{name}, please take your medicine now. {text}")),
    EYE_BREAK(1006, "Eye break", VoiceStyle.BUDDY, false, listOf(
        "Hey {name}, look away from the screen for 20 seconds.",
        "{name}, eye break! Look at something far away.")),
    POSTURE(1007, "Stretch", VoiceStyle.BUDDY, false, listOf(
        "{name}, stand up and stretch for a minute.",
        "Hey {name}, you've been sitting a while. Quick stretch?")),
    BRIEFING(1008, "Daily briefing", VoiceStyle.SMOOTH_AI, false, listOf("{briefing}")),
    MEAL(1009, "Meal", VoiceStyle.BUDDY, false, listOf(
        "Hey {name}, it's time for {text}.",
        "{name}, don't skip {text}!")),
    CUSTOM(2000, "Reminder", VoiceStyle.BUDDY, true, listOf(
        "Hey {name}, {text}",
        "{name}, reminder: {text}"))
}
