package com.nik.spark.brain

import android.content.Context
import com.nik.spark.core.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Optional smart chat through any OpenAI-compatible endpoint (cloud or a local server on Nik's PC).
 *  Set the base URL, model and key in Settings. Must be called off the main thread. */
object LlmClient {
    private val history = ArrayDeque<Pair<String, String>>()

    fun configured(c: Context) = Prefs.getString(c, "llm_base").isNotBlank() || Prefs.getString(c, "llm_key").isNotBlank()

    @Synchronized
    fun ask(c: Context, userText: String): String {
        val key = Prefs.getString(c, "llm_key")
        val base = Prefs.getString(c, "llm_base").ifBlank { "https://api.openai.com/v1" }.trimEnd('/')
        val model = Prefs.getString(c, "llm_model").ifBlank { "gpt-4o-mini" }
        val memory = Prefs.getString(c, "memory").ifBlank { "nothing yet" }
        val system = "You are SPARK, ${Prefs.name(c)}'s friendly, futuristic personal assistant. " +
            "Reply in 1 to 3 short, warm sentences that sound natural when spoken aloud. " +
            "If the user mixes Telugu or Hindi with English, you may do the same. " +
            "Things you remember about the user: $memory"

        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        history.forEach { msgs.put(JSONObject().put("role", it.first).put("content", it.second)) }
        msgs.put(JSONObject().put("role", "user").put("content", userText))
        val body = JSONObject().put("model", model).put("messages", msgs).put("max_tokens", 220).toString()

        val conn = (URL("$base/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 40_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            if (key.isNotBlank()) setRequestProperty("Authorization", "Bearer $key")
        }
        conn.outputStream.use { it.write(body.toByteArray()) }
        if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val answer = JSONObject(resp).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content").trim()

        history.addLast("user" to userText)
        history.addLast("assistant" to answer)
        while (history.size > 12) history.removeFirst()
        return answer
    }
}
