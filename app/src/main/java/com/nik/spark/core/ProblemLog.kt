package com.nik.spark.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Recent problems (AI, mic, voice, downloads) shown in Settings with a Copy button. */
object ProblemLog {
    private const val KEY = "problem_log"
    private var app: Context? = null
    var tick by mutableIntStateOf(0)

    fun init(c: Context) { app = c.applicationContext }

    @Synchronized
    fun add(area: String, msg: String?) {
        val c = app ?: return
        val a = runCatching { JSONArray(Prefs.getString(c, KEY, "[]")) }.getOrDefault(JSONArray())
        a.put(JSONObject().put("t", System.currentTimeMillis()).put("a", area).put("m", (msg ?: "unknown").take(400)))
        val out = JSONArray()
        for (i in maxOf(0, a.length() - 60) until a.length()) out.put(a.getJSONObject(i))
        Prefs.putString(c, KEY, out.toString())
        android.os.Handler(android.os.Looper.getMainLooper()).post { tick++ }
    }

    fun add(area: String, e: Throwable) = add(area, e.javaClass.simpleName + ": " + (e.message ?: ""))

    fun lines(c: Context): List<String> {
        val a = runCatching { JSONArray(Prefs.getString(c, KEY, "[]")) }.getOrDefault(JSONArray())
        val f = SimpleDateFormat("d MMM HH:mm:ss", Locale.US)
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            f.format(Date(o.getLong("t"))) + "  [" + o.getString("a") + "]  " + o.getString("m")
        }.reversed()
    }

    fun clear(c: Context) { Prefs.putString(c, KEY, "[]"); tick++ }
}
