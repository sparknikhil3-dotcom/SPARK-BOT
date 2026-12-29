package com.nik.spark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Palette from spark_bot_v3.html
val SparkNavy = Color(0xFF070B18)
val SparkPanel = Color(0xFF10182B)
val SparkPanel2 = Color(0xFF0C1324)
val SparkDeep = Color(0xFF173B50)
val SparkCyan = Color(0xFF46EAFF)
val SparkPurple = Color(0xFFA875FF)
val SparkText = Color(0xFFEEF5FF)
val Muted = Color(0xFF91A2BD)
val Line = Color(0x2B74CDFF)
val FieldBg = Color(0xFF081225)

@Composable
fun SparkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = SparkCyan, onPrimary = Color(0xFF07111F),
            secondary = SparkPurple, onSecondary = Color.White,
            background = SparkNavy, onBackground = SparkText,
            surface = SparkPanel, onSurface = SparkText,
            surfaceVariant = SparkPanel2, onSurfaceVariant = SparkText,
            outline = Color(0xFF30425F)
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides SparkText) { content() }
    }
}

fun Modifier.sparkBackground(): Modifier = this
    .background(SparkNavy)
    .background(Brush.radialGradient(listOf(Color(0x6624235A), Color.Transparent), center = Offset(900f, -100f), radius = 1100f))
    .background(Brush.radialGradient(listOf(Color(0x5506304A), Color.Transparent), center = Offset(0f, 900f), radius = 900f))

@Composable
fun Eyebrow(text: String) {
    Text(text, color = SparkCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
}

@Composable
fun Hero(plain: String, glow: String) {
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            append(plain)
            pushStyle(androidx.compose.ui.text.SpanStyle(color = SparkCyan))
            append(glow)
            pop()
        },
        fontSize = 28.sp, fontWeight = FontWeight.Bold, color = SparkText, lineHeight = 32.sp
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = SparkCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp))
}

/** Glass panel. */
@Composable
fun SparkCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xEE111B31), Color(0xF20B1223))))
            .border(1.dp, Line, shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun GradientButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (enabled) Brush.horizontalGradient(listOf(SparkCyan, Color(0xFF9B83FF))) else SolidColor(Color(0xFF2A3550)))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Color(0xFF07111F) else Muted, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
fun Pill(text: String, fg: Color = Color(0xFF8FEEFF), bg: Color = Color(0xFF192D43)) {
    Text(text, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 9.dp, vertical = 4.dp))
}
