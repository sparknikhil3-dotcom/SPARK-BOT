package com.nik.spark.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

/** Blue = idle, cyan = listening, purple = thinking, green = speaking/reminding, red = SOS. */
enum class OrbState(val color: Color, val label: String) {
    IDLE(Color(0xFF2F80FF), "Standing by"),
    LISTENING(Color(0xFF00E5FF), "Listening…"),
    THINKING(Color(0xFF9B5CFF), "Thinking…"),
    SPEAKING(Color(0xFF00E676), "Speaking"),
    ALERT(Color(0xFFFF3D57), "SOS active")
}

@Composable
fun SparkOrb(state: OrbState, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "orb")
    val pulse by t.animateFloat(
        initialValue = 0.88f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(if (state == OrbState.IDLE) 1800 else 600), RepeatMode.Reverse),
        label = "pulse"
    )
    val spin by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (state == OrbState.THINKING) 1500 else 6000, easing = LinearEasing)),
        label = "spin"
    )
    val color by animateColorAsState(state.color, tween(500), label = "color")

    Canvas(modifier) {
        val r = size.minDimension / 2f * 0.62f * pulse
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.45f), Color.Transparent), center, r * 1.6f), r * 1.6f, center)
        drawCircle(Brush.radialGradient(listOf(Color.White, color, color.copy(alpha = 0.25f)), center, r), r, center)
        val ring = r * 1.3f
        val topLeft = Offset(center.x - ring, center.y - ring)
        val arcSize = Size(ring * 2, ring * 2)
        rotate(spin) {
            drawArc(color, 0f, 100f, false, topLeft, arcSize, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            drawArc(color.copy(alpha = 0.6f), 180f, 60f, false, topLeft, arcSize, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}
