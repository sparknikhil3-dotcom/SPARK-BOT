package com.nik.spark.voice

import android.content.Context
import com.nik.spark.brain.GeminiHttp
import com.nik.spark.core.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Natural AI voices via Gemini TTS. Returns 16-bit mono PCM at 24 kHz. Short phrases are cached on the phone. */
object GeminiTts {
    fun synthesize(c: Context, text: String, voice: String, tone: String?): ByteArray {
        val prompt = if (tone.isNullOrBlank()) text else "$tone: $text"
        val dir = File(c.cacheDir, "tts").apply { mkdirs() }
        val f = File(dir, md5("$voice|$prompt") + ".pcm")
        if (f.exists() && f.length() > 0) return f.readBytes()

        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig",
                    JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
        val resp = GeminiHttp.post(c, Prefs.ttsModel(c), body, 45_000)
        var pcm = GeminiHttp.audio(resp) ?: throw IOException("No audio returned")
        if (pcm.size % 2 == 1) pcm = pcm.copyOf(pcm.size - 1)
        if (text.length < 300) {
            runCatching {
                f.writeBytes(pcm)
                val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: emptyList()
                if (files.size > 300) files.take(files.size - 300).forEach { it.delete() }
            }
        }
        return pcm
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
