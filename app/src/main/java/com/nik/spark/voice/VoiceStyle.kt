package com.nik.spark.voice

/** Voice personalities. Pitch and rate shape how each reminder sounds. */
enum class VoiceStyle(val label: String, val pitch: Float, val rate: Float) {
    SMOOTH_AI("Smooth AI", 0.85f, 0.95f),
    BUDDY("Friendly buddy", 1.15f, 1.08f),
    CALM("Calm", 0.95f, 0.85f),
    SOFT("Soft & caring", 1.05f, 0.88f),
    FIRM("Firm", 0.8f, 1.0f),
    NARRATOR("Narrator", 0.9f, 0.9f)
}
