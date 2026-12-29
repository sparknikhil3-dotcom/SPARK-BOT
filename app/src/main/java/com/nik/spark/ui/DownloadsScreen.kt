package com.nik.spark.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nik.spark.models.Downloads

@Composable
fun DownloadsScreen() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val view = LocalView.current
    val anyRunning = Downloads.state.values.any { it.running }
    DisposableEffect(anyRunning) {
        view.keepScreenOn = anyRunning
        onDispose { view.keepScreenOn = false }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Eyebrow("OFFLINE SPARK")
            Hero("Download ", "manager")
            Text("Download each once on Wi-Fi. After that SPARK hears, thinks and talks with no internet. " +
                "Downloads resume if they stop. The screen stays on while downloading.", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            Text("Free space on phone: ${Downloads.freeMb(ctx)} MB", color = SparkCyan, fontSize = 12.sp)
        }
        items(Downloads.items, key = { it.id }) { it ->
            val st = Downloads.state[it.id]
            val ready = remember(tick, st) { Downloads.isReady(ctx, it.id) }
            val disk = remember(tick, st) { Downloads.sizeOnDiskMb(ctx, it.id) }
            SparkCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(it.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (ready) Pill("READY", Color(0xFF8BF5C9), Color(0xFF102B2B)) else Pill("~${it.sizeMb} MB")
                }
                Text(it.detail, color = Muted, fontSize = 13.sp)
                if (st?.running == true) {
                    LinearProgressIndicator(progress = { st.percent / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(10.dp)),
                        color = SparkCyan, trackColor = Color(0xFF1A2940))
                    Text("${st.message}  ${st.percent}% · ${st.doneMb} / ${it.sizeMb} MB", color = Muted, fontSize = 12.sp)
                } else if (!st?.message.isNullOrBlank()) {
                    Text(st!!.message, color = Muted, fontSize = 12.sp)
                }
                if (ready) Text("On phone: $disk MB", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!ready && st?.running != true) GradientButton(if ((st?.doneMb ?: 0) > 0) "Resume" else "Download") {
                        Downloads.start(ctx, it.id); tick++
                    }
                    if (ready) TextButton(onClick = { Downloads.delete(ctx, it.id); tick++ }) {
                        Text("Delete", color = Color(0xFFFFC0D5))
                    }
                }
                if (it.needsToken) Text("Needs a free token: huggingface.co → Settings → Access Tokens, and tap \"Agree\" on the Gemma3-1B-IT page. " +
                    "Paste it in Settings → AI brain.", color = Muted, fontSize = 11.sp)
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}
