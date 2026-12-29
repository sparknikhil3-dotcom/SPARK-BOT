package com.nik.spark.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.nik.spark.core.Prefs
import com.nik.spark.ui.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Reminder(
    val code: Int,
    val type: ReminderType,
    var at: Long,
    val text: String = "",
    val repeatMin: Int = 0,
    val winStart: Int = -1,   // minutes of day, for windowed series (e.g. water 9 AM - 9 PM)
    val winEnd: Int = -1
) {
    fun toJson(): JSONObject = JSONObject().put("code", code).put("type", type.name).put("at", at)
        .put("text", text).put("repeat", repeatMin).put("ws", winStart).put("we", winEnd)

    companion object {
        fun from(o: JSONObject) = Reminder(
            o.getInt("code"), ReminderType.valueOf(o.getString("type")), o.getLong("at"),
            o.optString("text"), o.optInt("repeat"), o.optInt("ws", -1), o.optInt("we", -1)
        )
    }
}

/** Exact alarms that survive Doze. Reminders are saved so they can be restored after a reboot. */
object ReminderScheduler {
    private const val KEY = "reminders"
    const val NAG_OFFSET = 50000

    fun all(c: Context): List<Reminder> {
        val a = JSONArray(Prefs.getString(c, KEY, "[]"))
        return (0 until a.length()).mapNotNull { runCatching { Reminder.from(a.getJSONObject(it)) }.getOrNull() }
    }

    private fun save(c: Context, list: List<Reminder>) {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        Prefs.putString(c, KEY, a.toString())
    }

    fun find(c: Context, code: Int): Reminder? = all(c).firstOrNull { it.code == code }

    fun schedule(c: Context, r: Reminder) {
        save(c, all(c).filter { it.code != r.code } + r)
        setAlarm(c, r.code, r.at, r.type == ReminderType.WAKE_UP, ReminderReceiver.ACTION_FIRE, r.code, null, null)
    }

    fun cancel(c: Context, code: Int) {
        save(c, all(c).filter { it.code != code })
        am(c).cancel(pi(c, code, ReminderReceiver.ACTION_FIRE, code, null, null))
        cancelNag(c, code)
    }

    fun nextAt(hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun daily(c: Context, type: ReminderType, hour: Int, minute: Int, text: String = "") =
        schedule(c, Reminder(type.code, type, nextAt(hour, minute), text, 24 * 60))

    fun once(c: Context, type: ReminderType, at: Long, text: String): Int {
        val code = 2000 + (System.currentTimeMillis() % 40000).toInt()
        schedule(c, Reminder(code, type, at, text))
        return code
    }

    /** Repeating reminder inside a daily window, e.g. water every 60 min from 9 to 21. */
    fun series(c: Context, type: ReminderType, intervalMin: Int, startHour: Int, endHour: Int, text: String = "") {
        val r = Reminder(type.code, type, 0L, text, intervalMin, startHour * 60, endHour * 60)
        r.at = advance(r, System.currentTimeMillis())
        schedule(c, r)
    }

    fun advance(r: Reminder, from: Long): Long {
        if (r.repeatMin <= 0) return r.at
        val step = r.repeatMin * 60_000L
        var next = if (r.at <= 0) from + step else r.at
        while (next <= from) next += step
        if (r.winStart >= 0) {
            val cal = Calendar.getInstance().apply { timeInMillis = next }
            val mod = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            if (mod < r.winStart || mod > r.winEnd) {
                if (mod > r.winEnd) cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, r.winStart / 60)
                cal.set(Calendar.MINUTE, r.winStart % 60)
                cal.set(Calendar.SECOND, 0)
                next = cal.timeInMillis
            }
        }
        return next
    }

    fun afterFire(c: Context, r: Reminder) {
        if (r.repeatMin > 0) {
            r.at = advance(r, System.currentTimeMillis())
            schedule(c, r)
        } else {
            save(c, all(c).filter { it.code != r.code })
        }
    }

    fun rescheduleAll(c: Context) {
        val now = System.currentTimeMillis()
        all(c).forEach { r ->
            if (r.at <= now) {
                if (r.repeatMin > 0) { r.at = advance(r, now); schedule(c, r) } else cancel(c, r.code)
            } else {
                setAlarm(c, r.code, r.at, r.type == ReminderType.WAKE_UP, ReminderReceiver.ACTION_FIRE, r.code, null, null)
            }
        }
    }

    /** One-off repeat if Nik doesn't respond (e.g. 5 minutes later, louder). */
    fun nag(c: Context, code: Int, type: ReminderType, text: String, delayMin: Int) {
        setAlarm(c, code + NAG_OFFSET, System.currentTimeMillis() + delayMin * 60_000L, false,
            ReminderReceiver.ACTION_NAG, code, type.name, text)
    }

    fun cancelNag(c: Context, code: Int) {
        am(c).cancel(pi(c, code + NAG_OFFSET, ReminderReceiver.ACTION_NAG, code, null, null))
    }

    private fun am(c: Context) = c.getSystemService(AlarmManager::class.java)

    private fun pi(c: Context, req: Int, action: String, code: Int, type: String?, text: String?): PendingIntent {
        val i = Intent(c, ReminderReceiver::class.java).setAction(action).putExtra("code", code)
        type?.let { i.putExtra("type", it) }
        text?.let { i.putExtra("text", it) }
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun setAlarm(c: Context, req: Int, at: Long, alarmClock: Boolean, action: String, code: Int, type: String?, text: String?) {
        val am = am(c)
        val p = pi(c, req, action, code, type, text)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            when {
                exact && alarmClock -> {
                    val show = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), p)
                }
                exact -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
                else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
        }
    }
}
