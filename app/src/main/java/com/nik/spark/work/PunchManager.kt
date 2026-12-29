package com.nik.spark.work

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.text.format.DateUtils
import androidx.core.content.ContextCompat
import com.nik.spark.briefing.DailyBriefing
import com.nik.spark.core.Prefs
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.reminders.ReminderType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PunchEntry(val type: String, val time: Long, val ssid: String, val lat: Double?, val lng: Double?)

/** SPARK's own punch log with proof (time + Wi-Fi + GPS). It does not punch into a company system. */
object PunchManager {
    private const val KEY = "punch_log"

    fun all(c: Context): List<PunchEntry> {
        val a = JSONArray(Prefs.getString(c, KEY, "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            PunchEntry(o.getString("type"), o.getLong("time"), o.optString("ssid"),
                if (o.has("lat")) o.getDouble("lat") else null,
                if (o.has("lng")) o.getDouble("lng") else null)
        }
    }

    fun todayIn(c: Context): PunchEntry? = all(c).lastOrNull { it.type == "IN" && DateUtils.isToday(it.time) }
    fun todayOut(c: Context): PunchEntry? = all(c).lastOrNull { it.type == "OUT" && DateUtils.isToday(it.time) }

    fun isPunchedInNotOut(c: Context): Boolean {
        val i = todayIn(c) ?: return false
        val o = todayOut(c)
        return o == null || o.time < i.time
    }

    fun punch(c: Context, type: String): String {
        val now = System.currentTimeMillis()
        val o = JSONObject().put("type", type).put("time", now).put("ssid", WifiHelper.currentSsid(c))
        lastLocation(c)?.let { o.put("lat", it.latitude).put("lng", it.longitude) }
        val a = JSONArray(Prefs.getString(c, KEY, "[]"))
        a.put(o)
        val trimmed = JSONArray()
        val start = maxOf(0, a.length() - 400)
        for (i in start until a.length()) trimmed.put(a.getJSONObject(i))
        Prefs.putString(c, KEY, trimmed.toString())

        val code = if (type == "IN") ReminderType.PUNCH_IN.code else ReminderType.PUNCH_OUT.code
        ReminderScheduler.cancelNag(c, code)
        val t = fmt(now)
        return if (type == "IN") {
            learnHabit(c)
            "Punched in at $t. Time, Wi-Fi and location saved as proof."
        } else {
            "Punched out at $t. You worked ${"%.1f".format(Locale.US, todayHours(c))} hours today."
        }
    }

    fun status(c: Context): String {
        val week = "%.1f".format(Locale.US, weekHours(c))
        val inE = todayIn(c)
        return when {
            inE == null -> "You haven't punched in today. This week: $week hours."
            isPunchedInNotOut(c) -> "You're punched in since ${fmt(inE.time)}. This week: $week hours."
            else -> "You're done for today: ${"%.1f".format(Locale.US, todayHours(c))} hours. This week: $week hours."
        }
    }

    fun todayHours(c: Context): Double = hours(all(c).filter { DateUtils.isToday(it.time) }, true)

    fun weekHours(c: Context): Double {
        val from = System.currentTimeMillis() - 7 * 24 * 3_600_000L
        return hours(all(c).filter { it.time >= from }, false)
    }

    private fun hours(list: List<PunchEntry>, countOpen: Boolean): Double {
        var total = 0L
        var start: Long? = null
        for (e in list.sortedBy { it.time }) {
            if (e.type == "IN") start = e.time
            else {
                val s = start
                if (s != null) { total += e.time - s; start = null }
            }
        }
        val s = start
        if (countOpen && s != null) total += System.currentTimeMillis() - s
        return total / 3_600_000.0
    }

    /** Average punch-in time (minutes of day) from the last 5 punches. */
    fun learnedPunchInMinutes(c: Context): Int? {
        val ins = all(c).filter { it.type == "IN" }.takeLast(5)
        if (ins.size < 3) return null
        return ins.map {
            val cal = Calendar.getInstance().apply { timeInMillis = it.time }
            cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        }.average().toInt()
    }

    /** Habit learning: if no punch-in reminder exists, set one 10 minutes before the usual time. */
    private fun learnHabit(c: Context) {
        if (!Prefs.getBool(c, "habit_learning", true)) return
        if (ReminderScheduler.find(c, ReminderType.PUNCH_IN.code) != null) return
        val m = learnedPunchInMinutes(c) ?: return
        val r = (m - 10).coerceAtLeast(0)
        ReminderScheduler.daily(c, ReminderType.PUNCH_IN, r / 60, r % 60)
        Prefs.putString(c, "habit_note", "Learned: you usually punch in around ${DailyBriefing.fmtMin(m)}.")
    }

    fun fmt(t: Long): String = SimpleDateFormat("h:mm a", Locale.US).format(Date(t))

    @SuppressLint("MissingPermission")
    private fun lastLocation(c: Context): Location? {
        val fine = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }
}
