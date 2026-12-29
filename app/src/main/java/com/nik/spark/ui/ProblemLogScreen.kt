package com.nik.spark.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nik.spark.core.ProblemLog

@Composable
fun ProblemLogScreen() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val lines = remember(ProblemLog.tick) { ProblemLog.lines(ctx) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Eyebrow("DIAGNOSTICS")
            Hero("Problem ", "log")
            Text("If something doesn't work, tap Copy and paste it in the chat with Quick.", color = Muted, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                GradientButton("Copy all") {
                    val info = "SPARK 3.0 · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n"
                    clip.setText(AnnotatedString(info + lines.joinToString("\n")))
                    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                }
                TextButton(onClick = { ProblemLog.clear(ctx) }) { Text("Clear", color = Color(0xFFFFC0D5)) }
            }
        }
        if (lines.isEmpty()) item { SparkCard { Text("No problems recorded. 🎉", color = Muted) } }
        items(lines) { l -> SparkCard { Text(l, fontSize = 12.sp, lineHeight = 17.sp) } }
        item { Spacer(Modifier.height(20.dp)) }
    }
}
