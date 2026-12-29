package com.nik.spark.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nik.spark.core.Prefs
import com.nik.spark.service.SparkListenerService
import com.nik.spark.voice.Speaker
import com.nik.spark.widget.SparkWidget

data class ChatMsg(val fromUser: Boolean, val text: String)

/** Shared live state between the background listener, the widget and the screens. */
object SparkBus {
    private val main = Handler(Looper.getMainLooper())
    val messages = mutableStateListOf<ChatMsg>()
    var orb by mutableStateOf(OrbState.IDLE)
        private set
    var status by mutableStateOf("")
        private set
    var caption by mutableStateOf("")
        private set
    var soundOn by mutableStateOf(true)
        private set
    var hearing by mutableStateOf("")
        private set
    var micLevel by mutableFloatStateOf(0f)
        private set
    var lastWake by mutableStateOf("")
        private set

    fun postHearing(text: String, level: Float) { main.post { if (text.isNotBlank()) hearing = text; micLevel = level } }
    fun postWake(text: String) { main.post { lastWake = text } }

    fun add(fromUser: Boolean, text: String) {
        if (text.isBlank()) return
        main.post {
            messages.add(ChatMsg(fromUser, text))
            if (messages.size > 200) messages.removeAt(0)
        }
    }

    @JvmName("postOrb")
    fun setOrb(s: OrbState) { main.post { orb = s } }
    @JvmName("postStatus")
    fun setStatus(s: String) { main.post { status = s } }
    @JvmName("postCaption")
    fun setCaption(s: String) { main.post { caption = s } }

    fun loadSound(c: Context) { soundOn = Prefs.soundOn(c) }

    /** 🔊 toggle: off = replies only as messages (commands still work). */
    @JvmName("changeSound")
    fun setSound(c: Context, on: Boolean) {
        Prefs.setSoundOn(c, on)
        main.post { soundOn = on }
        if (!on) Speaker.stop(keepRemaining = true)
        SparkWidget.refresh(c)
        SparkListenerService.refreshNotification(c)
    }

    fun toggleSound(c: Context) = setSound(c, !Prefs.soundOn(c))
}
