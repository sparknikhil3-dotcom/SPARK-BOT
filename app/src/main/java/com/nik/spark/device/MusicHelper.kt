package com.nik.spark.device

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent

/** Controls whichever music app last played (Spotify, YouTube Music, local player). */
object MusicHelper {
    private fun am(c: Context) = c.getSystemService(AudioManager::class.java)

    private fun key(c: Context, code: Int) {
        val am = am(c)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    fun play(c: Context): String { key(c, KeyEvent.KEYCODE_MEDIA_PLAY); return "Playing your music." }
    fun pause(c: Context): String { key(c, KeyEvent.KEYCODE_MEDIA_PAUSE); return "Music paused." }
    fun next(c: Context): String { key(c, KeyEvent.KEYCODE_MEDIA_NEXT); return "Next song." }
    fun previous(c: Context): String { key(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS); return "Previous song." }

    fun louder(c: Context): String {
        repeat(2) { am(c).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0) }
        return "Louder."
    }

    fun softer(c: Context): String {
        repeat(2) { am(c).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0) }
        return "Softer."
    }
}
