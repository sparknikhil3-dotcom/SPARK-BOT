package com.nik.spark.brain

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.nik.spark.briefing.DailyBriefing
import com.nik.spark.core.Prefs
import com.nik.spark.creator.StoryTeller
import com.nik.spark.device.BatteryHelper
import com.nik.spark.device.CallHelper
import com.nik.spark.device.MusicHelper
import com.nik.spark.device.SosManager
import com.nik.spark.device.TorchController
import com.nik.spark.reminders.ReminderActions
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.reminders.ReminderType
import com.nik.spark.voice.VoiceStyle
import com.nik.spark.work.PunchManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Turns a heard or typed sentence into an action and a spoken reply. */
class CommandExecutor(context: Context) {
    private val c = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    data class Reply(
        val text: String,
        val style: VoiceStyle = VoiceStyle.BUDDY,
        val followUp: Boolean = false,
        val alert: Boolean = false
    )

    @Volatile var awaitingCallName = false
        private set

    private fun n() = Prefs.name(c)

    /** Callback always runs on the main thread. */
    fun handle(text: String, locked: Boolean, cb: (Reply) -> Unit) {
        if (awaitingCallName) {
            awaitingCallName = false
            val who = IntentParser.normalize(text)
            if (who.isNotBlank() && !who.contains("cancel")) { cb(call(who, locked)); return }
        }
        val cmd = IntentParser.parse(text)
        if (cmd is Cmd.Chat) { chat(cmd.text, cb); return }
        cb(run(cmd, locked))
    }

    private fun chat(text: String, cb: (Reply) -> Unit) {
        if (!LlmClient.configured(c)) {
            cb(Reply("I didn't catch a command there, ${n()}. Add an AI key in Settings and I can chat about anything."))
            return
        }
        Thread {
            val r = try { Reply(LlmClient.ask(c, IntentParser.stripWake(text))) }
            catch (e: Exception) { Reply("My smart brain is offline right now, ${n()}. Basic commands still work.") }
            main.post { cb(r) }
        }.start()
    }

    fun run(cmd: Cmd, locked: Boolean = false): Reply = when (cmd) {
        Cmd.TorchOn -> if (TorchController.set(c, true)) Reply("Torch on.") else Reply("I couldn't find a flashlight on this phone.")
        Cmd.TorchOff -> { TorchController.set(c, false); Reply("Torch off.") }
        Cmd.TorchToggle -> { TorchController.toggle(c); Reply(if (TorchController.isOn()) "Torch on." else "Torch off.") }
        is Cmd.Call -> if (cmd.who == null) {
            awaitingCallName = true
            Reply("Who should I call, ${n()}?", followUp = true)
        } else call(cmd.who, locked)
        Cmd.PlayMusic -> Reply(MusicHelper.play(c))
        Cmd.PauseMusic -> Reply(MusicHelper.pause(c))
        Cmd.NextTrack -> Reply(MusicHelper.next(c))
        Cmd.PrevTrack -> Reply(MusicHelper.previous(c))
        Cmd.Louder -> Reply(MusicHelper.louder(c))
        Cmd.Softer -> Reply(MusicHelper.softer(c))
        is Cmd.Story -> Reply(StoryTeller.tell(cmd.genre), VoiceStyle.NARRATOR)
        Cmd.WaterDone -> {
            val g = Prefs.addGlass(c)
            ReminderActions.dismiss(c, ReminderType.WATER.code)
            val goal = Prefs.waterGoal(c)
            Reply(if (g >= goal) "Amazing, ${n()}! $g glasses. You hit today's goal!" else "Nice! That's $g of $goal glasses today.")
        }
        Cmd.WaterStatus -> Reply("You've had ${Prefs.glasses(c)} of ${Prefs.waterGoal(c)} glasses today.")
        Cmd.PunchIn -> Reply(PunchManager.punch(c, "IN"), VoiceStyle.SMOOTH_AI)
        Cmd.PunchOut -> Reply(PunchManager.punch(c, "OUT"), VoiceStyle.SMOOTH_AI)
        Cmd.PunchStatus -> Reply(PunchManager.status(c), VoiceStyle.SMOOTH_AI)
        is Cmd.Alarm -> {
            val at = ReminderScheduler.nextAt(cmd.hour, cmd.minute)
            ReminderScheduler.once(c, ReminderType.WAKE_UP, at, "")
            Reply("Alarm set for ${fmt(at)}. I'll wake you with my voice.")
        }
        is Cmd.RemindIn -> {
            val text = cmd.text.ifBlank { "this is your reminder" }
            ReminderScheduler.once(c, ReminderType.CUSTOM, System.currentTimeMillis() + cmd.minutes * 60_000L, text)
            Reply("Okay, I'll remind you in ${cmd.minutes} minutes.")
        }
        Cmd.Time -> Reply("It's ${fmt(System.currentTimeMillis())}.")
        Cmd.Today -> Reply("Today is ${SimpleDateFormat("EEEE, d MMMM yyyy", Locale.US).format(Date())}.")
        Cmd.Battery -> Reply("Battery is at ${BatteryHelper.level(c)} percent" + (if (BatteryHelper.isCharging(c)) " and charging." else "."))
        Cmd.Sos -> Reply(SosManager.trigger(c), VoiceStyle.FIRM, alert = true)
        Cmd.Stop -> if (SosManager.active) Reply(SosManager.stop(c)) else {
            TorchController.stopBlink()
            Reply("Okay, stopped.")
        }
        Cmd.Briefing -> Reply(DailyBriefing.compose(c), VoiceStyle.SMOOTH_AI)
        is Cmd.Note -> { Prefs.append(c, "notes", fmt(System.currentTimeMillis()) + " - " + cmd.text); Reply("Noted.") }
        is Cmd.Remember -> { Prefs.append(c, "memory", cmd.text); Reply("Got it, I'll remember that ${cmd.text}.") }
        Cmd.Recall -> {
            val m = Prefs.getString(c, "memory")
            Reply(if (m.isBlank()) "Nothing yet. Say 'remember that' and tell me something." else "Here's what I remember: " + m.replace("\n", ". "))
        }
        Cmd.Done -> {
            val code = ReminderActions.lastCode(c)
            if (code < 0) Reply("Nothing pending, ${n()}.") else Reply(ReminderActions.done(c, code, ReminderActions.lastType(c)))
        }
        Cmd.Snooze -> {
            val code = ReminderActions.lastCode(c)
            if (code < 0) Reply("Nothing to snooze.")
            else Reply(ReminderActions.snooze(c, code, ReminderActions.lastType(c), ReminderActions.lastText(c)))
        }
        is Cmd.Calc -> Reply(calc(cmd))
        Cmd.Hello -> Reply(listOf(
            "Hey ${n()}! What can I do for you?",
            "Hi ${n()}, SPARK is here.",
            "I'm great, ${n()}. Ready when you are.").random())
        Cmd.Joke -> Reply(jokes.random())
        Cmd.Capabilities -> Reply("I can turn the torch on or off, make calls, play music, tell stories, remind you to drink water " +
            "and punch in or out, set voice alarms, track your work hours, give a daily briefing and trigger SOS. Just say Hey Spark.")
        is Cmd.Chat -> Reply("Let me think about that.")
    }

    private fun call(name: String, locked: Boolean): Reply {
        val m = CallHelper.find(c, name) ?: return Reply("I couldn't find $name in your contacts.")
        if (locked && !m.trusted) return Reply("${m.name} isn't in your trusted contacts. Please unlock your phone to call.")
        return if (CallHelper.call(c, m.number)) Reply("Calling ${m.name}.")
        else Reply("I need phone permission to make calls. Open SPARK to allow it.")
    }

    private fun calc(k: Cmd.Calc): String {
        val r = when (k.op) {
            "+", "plus" -> k.a + k.b
            "-", "minus" -> k.a - k.b
            "x", "*", "times", "into" -> k.a * k.b
            else -> if (k.b == 0.0) return "I can't divide by zero, ${n()}." else k.a / k.b
        }
        val s = if (r % 1.0 == 0.0) r.toLong().toString() else "%.2f".format(Locale.US, r)
        return "That's $s."
    }

    private fun fmt(t: Long) = SimpleDateFormat("h:mm a", Locale.US).format(Date(t))

    private val jokes = listOf(
        "Why did the phone wear glasses? Because it lost its contacts!",
        "I told my battery a joke. It didn't laugh, it was too drained.",
        "Why do programmers prefer dark mode? Because light attracts bugs.",
        "I'm not lazy, I'm in energy saving mode. Just like you after lunch, Nik."
    )
}
