package com.nik.spark.voice

import android.content.Context
import org.vosk.Model
import org.vosk.Recognizer
import org.json.JSONObject
import java.io.File

/** Offline speech model (Vosk, Indian English, ~36 MB). Used for the wake word and offline commands. */
object VoskModels {

    @Volatile private var model: Model? = null

    private fun root(c: Context) = File(c.applicationContext.filesDir, "vosk")

    fun modelDir(c: Context): File? = root(c).takeIf { it.exists() }
        ?.walkTopDown()?.maxDepth(3)?.firstOrNull { it.isDirectory && File(it, "am").isDirectory }

    fun isReady(c: Context) = modelDir(c) != null && com.nik.spark.models.Downloads.isReady(c, "vosk")

    @Synchronized
    fun load(c: Context): Model? {
        model?.let { return it }
        val d = modelDir(c) ?: return null
        return try { Model(d.absolutePath).also { model = it } } catch (e: Throwable) { null }
    }

    /** Offline transcription of a short 16 kHz PCM clip. Returns "" if the model isn't available. */
    fun transcribe(c: Context, pcm: ByteArray): String {
        val m = load(c) ?: return ""
        return try {
            val r = Recognizer(m, 16000f)
            try {
                r.acceptWaveForm(pcm, pcm.size)
                JSONObject(r.finalResult).optString("text").trim()
            } finally { r.close() }
        } catch (e: Throwable) { "" }
    }
}
