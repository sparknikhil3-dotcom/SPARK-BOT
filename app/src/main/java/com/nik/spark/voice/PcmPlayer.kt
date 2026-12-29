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
        stream?.stop()
    }

    @Volatile private var stream: Stream? = null

    /** One continuous track: audio is played while it is still being generated (no gaps between sentences). */
    class Stream(private val rate: Int, alarm: Boolean) {
        private val t: AudioTrack
        private var frames = 0L
        @Volatile private var stopped = false

        init {
            val attrs = AudioAttributes.Builder()
                .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            val fmt = AudioFormat.Builder().setSampleRate(rate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            t = AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(fmt)
                .setBufferSizeInBytes(maxOf(min, rate)).setTransferMode(AudioTrack.MODE_STREAM).build()
            t.play()
            stream = this
        }

        /** Returns false once stopped. */
        fun write(pcm: ByteArray): Boolean {
            if (stopped) return false
            var off = 0
            while (off < pcm.size && !stopped) {
                val n = t.write(pcm, off, minOf(8192, pcm.size - off))
                if (n <= 0) break
                off += n
            }
            frames += pcm.size / 2
            return !stopped
        }

        /** Waits until everything written so far has been heard. */
        fun drain() {
            val deadline = System.currentTimeMillis() + 3000 + frames * 1000 / rate
            while (!stopped && t.playbackHeadPosition.toLong() < frames && System.currentTimeMillis() < deadline) Thread.sleep(20)
        }

        fun stop() {
            stopped = true
            runCatching { t.pause(); t.flush() }
        }

        fun close() {
            runCatching { t.stop() }
            runCatching { t.release() }
            if (stream === this) stream = null
        }
    }
}
