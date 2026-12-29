package com.nik.spark.models

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.net.wifi.WifiManager
import androidx.compose.runtime.mutableStateMapOf
import com.nik.spark.core.Prefs
import com.nik.spark.core.ProblemLog
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Everything SPARK downloads once to work offline. Resumable, with progress, and deletable. */
object Downloads {
    enum class Kind { ZIP, TAR_BZ2, FILE }

    data class Item(
        val id: String,
        val title: String,
        val detail: String,
        val sizeMb: Int,
        val url: String,
        val kind: Kind,
        val dir: String,          // folder inside filesDir
        val needsToken: Boolean = false,
        val mirror: String? = null
    )

    data class State(val running: Boolean = false, val percent: Int = 0, val doneMb: Int = 0, val message: String = "")

    val items = listOf(
        Item("vosk", "\"Hey Spark\" + offline hearing", "Wake word, live captions, offline speech (Indian English)", 36,
            "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip", Kind.ZIP, "vosk"),
        Item("voices", "Human voices (Kokoro)", "Heart, Bella, Michael, George + Hindi voices. Works offline", 132,
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-multi-lang-v1_0.tar.bz2", Kind.TAR_BZ2, "kokoro"),
        Item("brain_qwen", "Offline brain: Qwen 2.5 (small & fast)", "Chats, stories, answers with no internet. No login needed", 520,
            "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            Kind.FILE, "llm/qwen",
            mirror = "https://hf-mirror.com/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"),
        Item("brain_gemma", "Offline brain: Gemma 3 1B (optional)", "Google's model. Needs a free Hugging Face token (Settings)", 555,
            "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task",
            Kind.FILE, "llm/gemma", needsToken = true,
            mirror = "https://hf-mirror.com/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task")
    )

    val state = mutableStateMapOf<String, State>()
    private val main = Handler(Looper.getMainLooper())

    fun item(id: String) = items.first { it.id == id }
    fun dir(c: Context, id: String) = File(c.applicationContext.filesDir, item(id).dir)

    fun isReady(c: Context, id: String): Boolean {
        val d = dir(c, id)
        if (!d.exists()) return false
        return File(d, ".ready").exists()
    }

    fun sizeOnDiskMb(c: Context, id: String): Int {
        val d = dir(c, id)
        if (!d.exists()) return 0
        return (d.walkTopDown().filter { it.isFile }.sumOf { it.length() } / 1_048_576).toInt()
    }

    private fun set(id: String, s: State) = main.post { state[id] = s }

    fun delete(c: Context, id: String) {
        dir(c, id).deleteRecursively()
        File(c.cacheDir, "$id.part").delete()
        set(id, State(message = "Deleted"))
        onChanged?.invoke(id)
    }

    /** Called (main thread) after an item is installed or deleted. */
    var onChanged: ((String) -> Unit)? = null

    fun freeMb(c: Context): Long = c.applicationContext.filesDir.usableSpace / 1_048_576

    fun start(c: Context, id: String) {
        if (state[id]?.running == true) return
        val app = c.applicationContext
        val it = item(id)
        set(id, State(true, 0, 0, "Starting…"))
        Thread {
            val part = File(app.cacheDir, "$id.part")
            val pm = app.getSystemService(PowerManager::class.java)
            val wake = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "spark:download")
            @Suppress("DEPRECATION")
            val wifi = app.getSystemService(WifiManager::class.java)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "spark:download")
            try {
                runCatching { wake?.acquire(2 * 60 * 60 * 1000L); wifi?.acquire() }
                val have = if (part.exists()) part.length() / 1_048_576 else 0L
                val need = (it.sizeMb * (if (it.kind == Kind.FILE) 1.1 else 3.5)).toLong() - have
                val free = freeMb(app)
                if (free < need) throw IOException("not enough space: need about $need MB free, phone has $free MB")
                try {
                    download(app, it, it.url, part)
                } catch (e: IOException) {
                    val m = it.mirror
                    if (m == null || e.message?.startsWith("not enough") == true || e.message?.contains("token") == true) throw e
                    ProblemLog.add("download " + id, "main link failed (${e.message}), trying backup link")
                    set(id, State(true, 0, (part.length() / 1_048_576).toInt(), "Trying backup link…"))
                    download(app, it, m, part)
                }
                set(id, State(true, 100, it.sizeMb, if (it.kind == Kind.FILE) "Installing…" else "Unpacking… (a minute)"))
                install(app, it, part)
                part.delete()
                set(id, State(false, 100, it.sizeMb, "Ready ✓"))
                main.post { onChanged?.invoke(id) }
            } catch (e: Exception) {
                ProblemLog.add("download " + id, e)
                set(id, State(false, 0, (part.length() / 1_048_576).toInt(), "Stopped: ${e.message}. Tap again to resume."))
            } finally {
                runCatching { if (wake?.isHeld == true) wake.release(); if (wifi?.isHeld == true) wifi.release() }
            }
        }.start()
    }

    private fun download(c: Context, it: Item, startUrl: String, part: File) {
        var url = startUrl
        var redirects = 0
        while (true) {
            val have = if (part.exists()) part.length() else 0L
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) SPARK-Bot")
            if (have > 0) conn.setRequestProperty("Range", "bytes=$have-")
            if (it.needsToken && (url.contains("huggingface.co") || url.contains("hf-mirror.com"))) {
                val t = Prefs.hfToken(c)
                if (t.isBlank()) throw IOException("add your Hugging Face token in Settings first")
                conn.setRequestProperty("Authorization", "Bearer $t")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: throw IOException("bad redirect")
                url = URL(URL(url), loc).toString()
                conn.disconnect()
                if (++redirects > 8) throw IOException("too many redirects")
                continue
            }
            if (code == 416) return
            if (code == 401 || code == 403) throw IOException("access denied (HTTP $code) - check token / accept the model licence")
            if (code !in 200..299) throw IOException("HTTP $code")
            val resume = code == 206
            val total = (if (resume) have else 0L) + conn.contentLengthLong.coerceAtLeast(0L)
            RandomAccessFile(part, "rw").use { raf ->
                if (resume) raf.seek(have) else raf.setLength(0)
                conn.inputStream.use { inp ->
                    val buf = ByteArray(128 * 1024)
                    var done = if (resume) have else 0L
                    var last = -1
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        raf.write(buf, 0, n)
                        done += n
                        val p = if (total > 0) (done * 100 / total).toInt() else 0
                        if (p != last) { last = p; set(it.id, State(true, p, (done / 1_048_576).toInt(), "Downloading…")) }
                    }
                    if (total > 0 && done < total) throw IOException("connection dropped at ${done / 1_048_576} MB")
                }
            }
            return
        }
    }

    private fun install(c: Context, it: Item, part: File) {
        val dest = dir(c, it.id)
        dest.deleteRecursively()
        dest.mkdirs()
        when (it.kind) {
            Kind.FILE -> {
                val target = File(dest, it.url.substringAfterLast('/'))
                if (!part.renameTo(target)) { part.copyTo(target, overwrite = true); part.delete() }
            }
            Kind.ZIP -> ZipInputStream(part.inputStream().buffered()).use { zin ->
                var e = zin.nextEntry
                while (e != null) {
                    val f = File(dest, e.name)
                    if (!f.canonicalPath.startsWith(dest.canonicalPath)) throw IOException("bad archive")
                    if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { o -> zin.copyTo(o) } }
                    e = zin.nextEntry
                }
            }
            Kind.TAR_BZ2 -> TarArchiveInputStream(BZip2CompressorInputStream(part.inputStream().buffered(1 shl 16))).use { tin ->
                var e = tin.nextEntry
                while (e != null) {
                    val f = File(dest, e.name)
                    if (!f.canonicalPath.startsWith(dest.canonicalPath)) throw IOException("bad archive")
                    if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { o -> tin.copyTo(o) } }
                    e = tin.nextEntry
                }
            }
        }
        File(dest, ".ready").writeText("ok")
    }
}
