package com.nik.spark.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Plays raw PCM (blocking). Call from a background thread. */
object PcmPlayer {
    @Volatile private var track: AudioTrack? = null

    fun play(pcm: ByteArray, sampleRate: Int, alarm: Boolean) {
        val attrs = AudioAttributes.Builder()
            .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val fmt = AudioFormat.Builder().setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        val min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(fmt)
            .setBufferSizeInBytes(maxOf(min, 16_384)).setTransferMode(AudioTrack.MODE_STREAM).build()
        track = t
        try {
            t.play()
            var off = 0
            while (off < pcm.size && track === t) {
                val n = t.write(pcm, off, minOf(8192, pcm.size - off))
                if (n <= 0) break
                off += n
            }
            val frames = pcm.size / 2
            val deadline = System.currentTimeMillis() + 4000
            while (track === t && t.playbackHeadPosition < frames && System.currentTimeMillis() < deadline) Thread.sleep(30)
        } finally {
            runCatching { t.stop() }
            runCatching { t.release() }
            if (track === t) track = null
        }
    }

    fun stop() {
        val t = track
        track = null
        runCatching { t?.pause(); t?.flush() }
    }
}
