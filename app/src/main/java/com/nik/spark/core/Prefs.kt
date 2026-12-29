package com.nik.spark.core

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Simple on-device storage for SPARK settings, water count, notes and memory. */
object Prefs {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("spark_prefs", Context.MODE_PRIVATE)

    fun getString(c: Context, key: String, def: String = ""): String = sp(c).getString(key, def) ?: def
    fun putString(c: Context, key: String, value: String) = sp(c).edit().putString(key, value).apply()
    fun getInt(c: Context, key: String, def: Int): Int = sp(c).getInt(key, def)
    fun putInt(c: Context, key: String, value: Int) = sp(c).edit().putInt(key, value).apply()
    fun getBool(c: Context, key: String, def: Boolean): Boolean = sp(c).getBoolean(key, def)
    fun putBool(c: Context, key: String, value: Boolean) = sp(c).edit().putBoolean(key, value).apply()

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun name(c: Context): String = getString(c, "name", "Nik").ifBlank { "Nik" }
    /** JARVIS (formal), BUDDY (casual) or SILENT (text only). */
    fun mode(c: Context): String = getString(c, "mode", "BUDDY")
    fun officeSsid(c: Context): String = getString(c, "office_ssid")
    fun emergencyNumber(c: Context): String = getString(c, "sos_number")

    /** Trusted contacts, stored as "mom=+9198xxxx, dad=+9199xxxx". */
    fun favourites(c: Context): Map<String, String> =
        getString(c, "favs").split(",").mapNotNull {
            val p = it.split("=")
            if (p.size == 2 && p[0].isNotBlank() && p[1].isNotBlank()) p[0].trim().lowercase() to p[1].trim() else null
        }.toMap()

    fun waterGoal(c: Context): Int = getInt(c, "water_goal", 8)
    fun glasses(c: Context): Int = getInt(c, "water_" + today(), 0)
    fun addGlass(c: Context): Int {
        val n = glasses(c) + 1
        putInt(c, "water_" + today(), n)
        return n
    }

    fun voiceFor(c: Context, type: String, def: String): String = getString(c, "voice_$type", def)
    fun setVoiceFor(c: Context, type: String, style: String) = putString(c, "voice_$type", style)

    fun append(c: Context, key: String, line: String) {
        val cur = getString(c, key)
        putString(c, key, (if (cur.isBlank()) "" else cur + "\n") + line)
    }

    // ---- Gemini / voices ----
    fun geminiKey(c: Context): String = getString(c, "gemini_key").trim()
    fun geminiModel(c: Context): String = getString(c, "gemini_model").trim().ifBlank { "gemini-2.5-flash" }
    fun ttsModel(c: Context): String = getString(c, "tts_model").trim().ifBlank { "gemini-2.5-flash-preview-tts" }
    fun replyVoice(c: Context): String = getString(c, "reply_voice").ifBlank { "ai:Kore" }
    fun deviceVoice(c: Context): String = getString(c, "device_voice")
}
