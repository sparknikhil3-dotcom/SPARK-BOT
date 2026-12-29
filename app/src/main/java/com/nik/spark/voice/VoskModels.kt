package com.nik.spark.voice

import android.content.Context
import org.vosk.Model
import org.vosk.Recognizer
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Offline speech model (Vosk, Indian English, ~36 MB). Used for the wake word and offline commands. */
object VoskModels {
    const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"

    @Volatile private var model: Model? = null
    @Volatile var downloading = false
        private set

    private fun root(c: Context) = File(c.applicationContext.filesDir, "vosk")

    fun modelDir(c: Context): File? = root(c).takeIf { it.exists() }
        ?.walkTopDown()?.maxDepth(3)?.firstOrNull { it.isDirectory && File(it, "am").isDirectory }

    fun isReady(c: Context) = modelDir(c) != null

    @Synchronized
    fun load(c: Context): Model? {
        model?.let { return it }
        val d = modelDir(c) ?: return null
        return try { Model(d.absolutePath).also { model = it } } catch (e: Throwable) { null }
    }

    /** Callbacks run on a background thread. */
    fun download(c: Context, onProgress: (Int) -> Unit, onDone: (Boolean, String) -> Unit) {
        if (downloading) return
        downloading = true
        val app = c.applicationContext
        Thread {
            val tmp = File(app.cacheDir, "vosk.zip")
            try {
                val conn = URL(MODEL_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 20_000
                conn.readTimeout = 60_000
                conn.instanceFollowRedirects = true
                val total = conn.contentLengthLong
                conn.inputStream.use { inp ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var last = -1
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) {
                                val p = (read * 100 / total).toInt()
                                if (p != last) { last = p; onProgress(p) }
                            }
                        }
                    }
                }
                val dest = root(app)
                dest.deleteRecursively()
                dest.mkdirs()
                ZipInputStream(tmp.inputStream().buffered()).use { zin ->
                    var e = zin.nextEntry
                    while (e != null) {
                        val f = File(dest, e.name)
                        if (!f.canonicalPath.startsWith(dest.canonicalPath)) throw IOException("Bad zip entry")
                        if (e.isDirectory) f.mkdirs() else {
                            f.parentFile?.mkdirs()
                            f.outputStream().use { zin.copyTo(it) }
                        }
                        e = zin.nextEntry
                    }
                }
                tmp.delete()
                val ok = isReady(app)
                onDone(ok, if (ok) "Wake-word model ready" else "Model files not found in download")
            } catch (e: Exception) {
                onDone(false, e.message ?: "Download failed")
            } finally {
                downloading = false
            }
        }.start()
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
