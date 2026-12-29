package com.nik.spark.device

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper

/** Torch control. Works on the lock screen. Auto-off after 10 minutes saves battery. */
object TorchController {
    @Volatile private var on = false
    @Volatile private var blinking = false
    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private val autoOff = Runnable { app?.let { set(it, false) } }

    fun isOn() = on

    private fun cameraId(c: Context): String? {
        val cm = c.getSystemService(CameraManager::class.java)
        return cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }

    fun set(c: Context, enable: Boolean): Boolean {
        app = c.applicationContext
        val id = runCatching { cameraId(c) }.getOrNull() ?: return false
        return try {
            c.getSystemService(CameraManager::class.java).setTorchMode(id, enable)
            on = enable
            main.removeCallbacks(autoOff)
            if (enable) main.postDelayed(autoOff, 10 * 60_000L)
            true
        } catch (e: Exception) { false }
    }

    fun toggle(c: Context): Boolean = set(c, !on)

    /** Morse SOS: ... --- ... */
    fun blinkSos(c: Context, rounds: Int = 15) {
        if (blinking) return
        blinking = true
        val dot = 200L
        val dash = 600L
        val pattern = longArrayOf(dot, dot, dot, dash, dash, dash, dot, dot, dot)
        Thread {
            outer@ for (r in 0 until rounds) {
                for (d in pattern) {
                    if (!blinking) break@outer
                    set(c, true); Thread.sleep(d)
                    set(c, false); Thread.sleep(200)
                }
                Thread.sleep(1000)
            }
            blinking = false
            set(c, false)
        }.start()
    }

    fun stopBlink() { blinking = false }
}
