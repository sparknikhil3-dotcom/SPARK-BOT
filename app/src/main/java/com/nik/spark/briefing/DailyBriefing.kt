package com.nik.spark.briefing

import android.content.Context
import android.text.format.DateUtils
import com.nik.spark.core.Prefs
import com.nik.spark.device.BatteryHelper
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.work.PunchManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Morning briefing. Weather and traffic arrive with the Navigation phase (they need online APIs). */
object DailyBriefing {
    fun compose(c: Context): String {
        val name = Prefs.name(c)
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val greet = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }
        val date = SimpleDateFormat("EEEE, d MMMM", Locale.US).format(cal.time)
        val time = SimpleDateFormat("h:mm a", Locale.US).format(cal.time)
        val sb = StringBuilder("$greet $name. It's $date, $time. ")
        sb.append("Battery is at ${BatteryHelper.level(c)} percent. ")
        sb.append("Your water goal today is ${Prefs.waterGoal(c)} glasses, and you've had ${Prefs.glasses(c)} so far. ")
        PunchManager.learnedPunchInMinutes(c)?.let { sb.append("You usually punch in around ${fmtMin(it)}. ") }
        val count = ReminderScheduler.all(c).count { DateUtils.isToday(it.at) }
        if (count > 0) sb.append("You have $count reminders lined up today. ")
        sb.append("Have a great day!")
        return sb.toString()
    }

    fun fmtMin(m: Int): String {
        val h = m / 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        return String.format(Locale.US, "%d:%02d %s", h12, m % 60, if (h < 12) "AM" else "PM")
    }
}
