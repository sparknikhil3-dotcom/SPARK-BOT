package com.nik.spark.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SparkNavy = Color(0xFF060B1F)
val SparkPanel = Color(0xFF0E1733)
val SparkDeep = Color(0xFF16224F)
val SparkCyan = Color(0xFF00E5FF)
val SparkPurple = Color(0xFF9B5CFF)
val SparkText = Color(0xFFE6F1FF)
val Muted = Color(0xFF8FA3C7)

@Composable
fun SparkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = SparkCyan, onPrimary = Color.Black,
            secondary = SparkPurple, onSecondary = Color.White,
            background = SparkNavy, onBackground = SparkText,
            surface = SparkPanel, onSurface = SparkText,
            surfaceVariant = SparkDeep, onSurfaceVariant = SparkText
        ),
        content = content
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = SparkCyan, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun SparkCard(content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SparkPanel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}
