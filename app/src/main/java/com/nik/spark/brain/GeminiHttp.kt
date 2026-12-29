package com.nik.spark.brain

import android.content.Context
import android.util.Base64
import com.nik.spark.core.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimal Gemini REST client. The API key is read from the phone's settings only. Call off the main thread. */
object GeminiHttp {
    fun post(c: Context, model: String, body: JSONObject, readTimeoutMs: Int = 45_000): JSONObject {
        val key = Prefs.geminiKey(c)
        if (key.isBlank()) throw IOException("No Gemini API key. Add it in Settings.")
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", key)
        }
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val txt = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = runCatching { JSONObject(txt).getJSONObject("error").getString("message") }.getOrDefault("HTTP $code")
            throw IOException(msg)
        }
        return JSONObject(txt)
    }

    private fun parts(resp: JSONObject): JSONArray? = resp.optJSONArray("candidates")?.optJSONObject(0)
        ?.optJSONObject("content")?.optJSONArray("parts")

    fun text(resp: JSONObject): String {
        val p = parts(resp) ?: return ""
        val sb = StringBuilder()
        for (i in 0 until p.length()) {
            val o = p.getJSONObject(i)
            if (!o.optBoolean("thought", false)) sb.append(o.optString("text"))
        }
        return sb.toString().trim()
    }

    fun audio(resp: JSONObject): ByteArray? {
        val p = parts(resp) ?: return null
        for (i in 0 until p.length()) {
            val o = p.getJSONObject(i)
            val d = o.optJSONObject("inlineData") ?: o.optJSONObject("inline_data") ?: continue
            return Base64.decode(d.getString("data"), Base64.DEFAULT)
        }
        return null
    }

    /** Simple one-shot text prompt. */
    fun ask(c: Context, prompt: String, model: String = Prefs.geminiModel(c), timeoutMs: Int = 90_000): String {
        val body = JSONObject().put("contents", JSONArray().put(
            JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
        return text(post(c, model, body, timeoutMs))
    }
}
