package com.nik.spark.studio

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nik.spark.brain.GeminiHttp
import com.nik.spark.core.Prefs
import org.json.JSONArray
import org.json.JSONObject

data class StudioProject(
    val id: Long,
    val title: String,
    val idea: String,
    val lang: String,
    val output: String,
    val date: String,
    val plan: String = "",
    val stage: Int = 0,
    val status: String = "PLANNED"
)

/** Projects saved on the phone. */
object StudioStore {
    private const val KEY = "studio_projects"

    fun all(c: Context): List<StudioProject> {
        val a = runCatching { JSONArray(Prefs.getString(c, KEY, "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).mapNotNull { i ->
            runCatching {
                val o = a.getJSONObject(i)
                StudioProject(o.getLong("id"), o.getString("title"), o.getString("idea"), o.getString("lang"),
                    o.getString("output"), o.getString("date"), o.optString("plan"), o.optInt("stage"), o.optString("status", "PLANNED"))
            }.getOrNull()
        }
    }

    private fun save(c: Context, list: List<StudioProject>) {
        val a = JSONArray()
        list.takeLast(60).forEach {
            a.put(JSONObject().put("id", it.id).put("title", it.title).put("idea", it.idea).put("lang", it.lang)
                .put("output", it.output).put("date", it.date).put("plan", it.plan).put("stage", it.stage).put("status", it.status))
        }
        Prefs.putString(c, KEY, a.toString())
    }

    fun upsert(c: Context, p: StudioProject) = save(c, all(c).filter { it.id != p.id } + p)
    fun delete(c: Context, id: Long) = save(c, all(c).filter { it.id != id })
}

/** Live task monitor + Gemini production plans (the Studio from spark_bot_v3.html). */
object Studio {
    var runState by mutableStateOf("idle")          // idle | running | success | failed
    var message by mutableStateOf("No task is running.")
    var output by mutableStateOf("")
    var stage by mutableIntStateOf(0)
    var active by mutableStateOf<StudioProject?>(null)
    var tick by mutableIntStateOf(0)

    private val main = Handler(Looper.getMainLooper())

    val stages = listOf(
        "Idea and creative brief",
        "Script and scene breakdown",
        "Images and video assets",
        "Voice, edit and subtitles",
        "Review and publish"
    )

    fun open(p: StudioProject) {
        active = p
        output = p.plan
        stage = p.stage
        runState = if (p.plan.isNotBlank()) "success" else "idle"
        message = if (p.plan.isNotBlank()) "Saved production brief." else "No task is running."
    }

    fun build(c: Context, p: StudioProject) {
        if (runState == "running") return
        val app = c.applicationContext
        active = p
        runState = "running"
        message = "Sending production brief to Gemini…"
        output = ""
        stage = 0
        Thread {
            try {
                val plan = if (Prefs.geminiKey(app).isNotBlank() && com.nik.spark.core.Net.online(app)) {
                    GeminiHttp.ask(app, prompt(p))
                } else {
                    val offline = com.nik.spark.brain.LocalLlm.ask(app,
                        "Write a short YouTube production plan with title ideas, a hook, a scene-by-scene script and 3 Shorts ideas. " +
                        "Idea: " + p.idea + ". Language: " + p.lang + ".")
                        ?: throw java.io.IOException("No internet and no offline brain downloaded")
                    "(Made offline by SPARK's own brain. Connect to the internet for a full Gemini plan.)\n\n" + offline
                }
                main.post {
                    val done = p.copy(plan = plan, stage = 2, status = "PLAN READY")
                    StudioStore.upsert(app, done)
                    active = done
                    output = plan.ifBlank { "The AI returned an empty response." }
                    runState = "success"
                    message = "AI production brief received."
                    stage = 2
                    tick++
                }
            } catch (e: Exception) {
                main.post {
                    StudioStore.upsert(app, p.copy(status = "FAILED"))
                    output = "AI production request failed: ${e.message}\n\nYour project is saved. Check your Gemini key in Settings and your internet, then tap Retry."
                    runState = "failed"
                    message = "AI request failed."
                    stage = 0
                    tick++
                }
            }
        }.start()
    }

    private fun prompt(p: StudioProject) = """
You are SPARK Studio, an expert YouTube producer and storyteller.
Create a complete, original production plan.
Idea: ${p.idea}
Language: ${p.lang}
Output: ${p.output}

Include these sections with clear headings in capital letters:
1. TITLE OPTIONS (3 catchy titles)
2. HOOK (first 3 seconds)
3. FULL SCRIPT with SCENE BREAKDOWN: for each scene give scene number, duration, visuals (a detailed image prompt), and the narration lines
4. SHORTS (if requested): 3 vertical 9:16 cut-downs under 60 seconds with hook and lines
5. THUMBNAIL IDEAS (3)
6. DESCRIPTION, TAGS and HASHTAGS
7. MUSIC and SOUND EFFECTS suggestions (royalty-free styles)
Write narration in the requested language. Use plain text only, no markdown symbols like ** or #.
""".trimIndent()
}
