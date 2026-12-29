package com.nik.spark.brain

sealed class Cmd {
    object TorchOn : Cmd()
    object TorchOff : Cmd()
    object TorchToggle : Cmd()
    data class Call(val who: String?) : Cmd()
    object PlayMusic : Cmd()
    object PauseMusic : Cmd()
    object NextTrack : Cmd()
    object PrevTrack : Cmd()
    object Louder : Cmd()
    object Softer : Cmd()
    data class Story(val genre: String?) : Cmd()
    object WaterDone : Cmd()
    object WaterStatus : Cmd()
    object PunchIn : Cmd()
    object PunchOut : Cmd()
    object PunchStatus : Cmd()
    data class Alarm(val hour: Int, val minute: Int) : Cmd()
    data class RemindIn(val minutes: Int, val text: String) : Cmd()
    object Time : Cmd()
    object Today : Cmd()
    object Battery : Cmd()
    object Sos : Cmd()
    object Stop : Cmd()
    object Briefing : Cmd()
    data class Note(val text: String) : Cmd()
    data class Remember(val text: String) : Cmd()
    object Recall : Cmd()
    object Done : Cmd()
    object Snooze : Cmd()
    data class Calc(val a: Double, val op: String, val b: Double) : Cmd()
    object Hello : Cmd()
    object Joke : Cmd()
    object Capabilities : Cmd()
    data class Chat(val text: String) : Cmd()
}

/** Offline intent detection. Understands English mixed with common Telugu and Hindi words. */
object IntentParser {
    val WAKE = Regex("\\b(?:(?:hey|hi|hai|hello|ok|okay)\\s+)?spa+r?k(?:s|y|ey)?\\b")

    private val swaps = listOf(
        "cheyyi" to "on", "cheyi" to "on", "chey" to "on", "veyyi" to "on", "jalao" to "on", "chalu" to "on", "karo" to "on",
        "aapu" to "off", "aapey" to "off", "band" to "off", "bujhao" to "off", "bandh" to "off",
        "bajao" to "play", "pettu" to "play", "chalao" to "play", "lagao" to "play",
        "katha" to "story", "kahani" to "story", "kathalu" to "story",
        "neellu" to "water", "paani" to "water", "nillu" to "water"
    )

    /** Removes "hey spark" wherever it appears and returns what follows. */
    fun stripWake(raw: String): String {
        val lower = raw.lowercase().trim()
        val m = WAKE.find(lower) ?: return lower
        return lower.substring(m.range.last + 1).trim(' ', ',', '.', '!', '?')
    }

    fun normalize(raw: String): String {
        var t = stripWake(raw).replace(Regex("[?!.,]"), " ")
        swaps.forEach { (a, b) -> t = t.replace(Regex("\\b$a\\b"), b) }
        return t.replace(Regex("\\s+"), " ").trim()
    }

    private fun has(t: String, vararg words: String) =
        words.any { Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(t) }

    private val callRx = Regex("^(make (a )?call|call|phone|dial|ring)\\b(.*)$")
    private val alarmRx = Regex("(?:wake me(?: up)?|set (?:an )?alarm|alarm)(?: at| for)?\\s+(\\d{1,2})(?:[: ](\\d{2}))?\\s*(am|pm|a m|p m)?")
    private val remindInRx = Regex("remind me in (\\d+)\\s*(min|mins|minute|minutes|hour|hours)\\s*(?:to\\s+)?(.*)")
    private val remindToRx = Regex("remind me to (.+) in (\\d+)\\s*(min|mins|minute|minutes|hour|hours)")
    private val noteRx = Regex("^(?:note|take a note|note down|write down)\\s+(.+)")
    private val rememberRx = Regex("^remember (?:that )?(.+)")
    private val calcRx = Regex("(-?\\d+(?:\\.\\d+)?)\\s*(\\+|-|x|\\*|/|plus|minus|times|into|divided by)\\s*(-?\\d+(?:\\.\\d+)?)")

    fun parse(raw: String): Cmd {
        val t = normalize(raw)
        if (t.isBlank()) return Cmd.Hello
        val torch = has(t, "torch", "flashlight", "flash light", "light")
        val call = callRx.find(t)
        val alarm = alarmRx.find(t)
        val remIn = remindInRx.find(t)
        val remTo = remindToRx.find(t)
        val note = noteRx.find(t)
        val remember = rememberRx.find(t)
        val calc = calcRx.find(t)

        return when {
            has(t, "sos", "emergency", "bachao", "save me") || t == "help" || t == "help me" -> Cmd.Sos
            has(t, "stop", "cancel", "shut up", "quiet", "enough") && !torch && !has(t, "music", "song") -> Cmd.Stop
            torch && has(t, "off") -> Cmd.TorchOff
            torch && has(t, "on", "start") -> Cmd.TorchOn
            torch -> Cmd.TorchToggle
            call != null -> Cmd.Call(call.groupValues[3].replace(Regex("^\\s*(to|my)\\s+"), "").trim().ifBlank { null })
            has(t, "story", "stories") -> Cmd.Story(detectGenre(t))
            has(t, "pause") || (has(t, "stop", "off") && has(t, "music", "song")) -> Cmd.PauseMusic
            has(t, "next song", "next track", "skip song", "next") -> Cmd.NextTrack
            has(t, "previous", "last song") -> Cmd.PrevTrack
            has(t, "louder", "volume up", "increase volume") -> Cmd.Louder
            has(t, "softer", "volume down", "lower volume", "decrease volume") -> Cmd.Softer
            has(t, "music", "song", "songs", "playlist") || t == "play" -> Cmd.PlayMusic
            has(t, "water") && has(t, "how much", "how many", "status", "count") -> Cmd.WaterStatus
            has(t, "water") && has(t, "drank", "done", "had", "finished", "drink", "drunk") -> Cmd.WaterDone
            has(t, "punch in", "punched in", "clock in") -> Cmd.PunchIn
            has(t, "punch out", "punched out", "clock out") -> Cmd.PunchOut
            has(t, "punch", "hours", "worked") -> Cmd.PunchStatus
            alarm != null -> {
                var h = alarm.groupValues[1].toInt()
                val m = alarm.groupValues[2].ifBlank { "0" }.toInt()
                val ap = alarm.groupValues[3].replace(" ", "")
                if (ap == "pm" && h < 12) h += 12
                if (ap == "am" && h == 12) h = 0
                Cmd.Alarm(h.coerceIn(0, 23), m.coerceIn(0, 59))
            }
            remIn != null -> Cmd.RemindIn(minutes(remIn.groupValues[1], remIn.groupValues[2]), remIn.groupValues[3].trim())
            remTo != null -> Cmd.RemindIn(minutes(remTo.groupValues[2], remTo.groupValues[3]), remTo.groupValues[1].trim())
            note != null -> Cmd.Note(note.groupValues[1])
            has(t, "what do you remember", "what do you know about me") -> Cmd.Recall
            remember != null -> Cmd.Remember(remember.groupValues[1])
            has(t, "snooze", "later") -> Cmd.Snooze
            has(t, "done", "finished", "completed", "ok done") -> Cmd.Done
            calc != null -> Cmd.Calc(calc.groupValues[1].toDouble(), calc.groupValues[2], calc.groupValues[3].toDouble())
            has(t, "briefing", "good morning", "plan my day", "my day") -> Cmd.Briefing
            has(t, "time") -> Cmd.Time
            has(t, "date", "what day", "today") -> Cmd.Today
            has(t, "battery", "charge", "charging") -> Cmd.Battery
            has(t, "joke", "funny", "make me laugh") -> Cmd.Joke
            has(t, "what can you do", "features", "your powers") -> Cmd.Capabilities
            has(t, "hello", "hi", "hey", "how are you", "yo") && t.split(" ").size <= 4 -> Cmd.Hello
            else -> Cmd.Chat(raw)
        }
    }

    private fun minutes(n: String, unit: String) = n.toInt() * (if (unit.startsWith("hour")) 60 else 1)

    private fun detectGenre(t: String): String? = when {
        has(t, "kids", "kid", "child", "children", "moral") -> "kids"
        has(t, "horror", "scary", "ghost", "dark") -> "horror"
        has(t, "mystery", "detective", "crime") -> "mystery"
        has(t, "motivation", "motivational", "inspiring", "inspire") -> "motivation"
        has(t, "fantasy", "magic", "dragon", "kingdom") -> "fantasy"
        has(t, "sci-fi", "scifi", "science fiction", "space", "robot", "future") -> "scifi"
        has(t, "funny", "comedy") -> "comedy"
        has(t, "bedtime", "sleep", "night") -> "bedtime"
        else -> null
    }
}
