package com.nik.spark.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class ChatMsg(val fromUser: Boolean, val text: String)

/** Shared live state between the background listener and the screens. */
object SparkBus {
    private val main = Handler(Looper.getMainLooper())
    val messages = mutableStateListOf<ChatMsg>()
    var orb by mutableStateOf(OrbState.IDLE)
        private set
    var status by mutableStateOf("")
        private set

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
}
