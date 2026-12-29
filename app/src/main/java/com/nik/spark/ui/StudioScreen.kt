package com.nik.spark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nik.spark.core.Prefs
import com.nik.spark.studio.Studio
import com.nik.spark.studio.StudioProject
import com.nik.spark.studio.StudioStore
import com.nik.spark.voice.Speaker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LANGS = listOf("English", "Telugu", "Telugu + English", "Hindi")
private val OUTPUTS = listOf("1 long video + 3 Shorts", "Long video only", "Shorts only")

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = Color(0xFF14334B), selectedLabelColor = SparkCyan,
    containerColor = SparkPanel2, labelColor = Muted)

@Composable
fun StudioScreen() {
    var section by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(10.dp))
        Eyebrow("YOUR IDEAS. POWERED BY AI.")
        Hero("SPARK ", "Studio")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
            listOf("Create", "Production Flow", "My Projects").forEachIndexed { i, l ->
                FilterChip(selected = section == i, onClick = { section = i }, label = { Text(l) }, colors = chipColors())
            }
        }
        when (section) {
            0 -> CreatePane { section = 1 }
            1 -> FlowPane()
            else -> ProjectsPane { section = 1 }
        }
    }
}

@Composable
private fun CreatePane(onStarted: () -> Unit) {
    val ctx = LocalContext.current
    var idea by remember { mutableStateOf("") }
    var lang by remember { mutableStateOf(LANGS[0]) }
    var output by remember { mutableStateOf(OUTPUTS[0]) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SparkCard {
                Text("✦ Start a new creation", fontWeight = FontWeight.Bold)
                Text("Describe what you want SPARK to make.", color = Muted, fontSize = 12.sp)
                OutlinedTextField(idea, { idea = it }, Modifier.fillMaxWidth().height(130.dp),
                    placeholder = { Text("Example: a 3-minute Telugu mystery story set in a village, with a surprising ending…") },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = FieldBg, unfocusedContainerColor = FieldBg,
                        focusedBorderColor = SparkCyan, unfocusedBorderColor = Color(0xFF30425F)))
                Text("LANGUAGE", color = Muted, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LANGS.take(2).forEach { l -> FilterChip(lang == l, { lang = l }, { Text(l, fontSize = 12.sp) }, colors = chipColors()) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LANGS.drop(2).forEach { l -> FilterChip(lang == l, { lang = l }, { Text(l, fontSize = 12.sp) }, colors = chipColors()) }
                }
                Text("OUTPUT", color = Muted, fontSize = 11.sp)
                OUTPUTS.forEach { o -> FilterChip(output == o, { output = o }, { Text(o, fontSize = 12.sp) }, colors = chipColors()) }
                GradientButton("✧ Build production plan", Modifier.fillMaxWidth(),
                    enabled = idea.isNotBlank() && Studio.runState != "running") {
                    val t = idea.trim()
                    val p = StudioProject(System.currentTimeMillis(), if (t.length > 58) t.take(58) + "…" else t, t, lang, output,
                        SimpleDateFormat("d MMM yyyy", Locale.US).format(Date()))
                    StudioStore.upsert(ctx, p)
                    Studio.tick++
                    Studio.build(ctx, p)
                    idea = ""
                    onStarted()
                }
                Text(
                    if (Prefs.geminiKey(ctx).isBlank()) "Add your Gemini API key in Settings to generate plans."
                    else "Plans come from Gemini. Image/video rendering, voice-over and YouTube upload arrive in Phase 2.",
                    color = Color(0xFFC9C1E9), fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x66251B3B)).padding(10.dp))
            }
        }
        item {
            SparkCard {
                Text("Studio modules", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("✍️", "Script Lab", "Stories & dialogue", Modifier.weight(1f))
                    Tile("🎨", "Visual Studio", "Image concepts", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("🎙️", "Voice Lab", "Narration planning", Modifier.weight(1f))
                    Tile("🎬", "Video Editor", "Scene assembly", Modifier.weight(1f))
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun Tile(icon: String, title: String, sub: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(13.dp)).background(Color(0xFF0A1428)).padding(12.dp)) {
        Text(icon, fontSize = 18.sp)
        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(sub, color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun RunBadge(state: String) {
    val (label, fg, bg) = when (state) {
        "running" -> Triple("● RUNNING", Color(0xFFFFE2A6), Color(0xFF382B16))
        "success" -> Triple("● COMPLETED", Color(0xFF8BF5C9), Color(0xFF102B2B))
        "failed" -> Triple("● FAILED", Color(0xFFFFB5C2), Color(0xFF351A29))
        else -> Triple("● IDLE · WAITING", Color(0xFFAAB9D0), Color(0xFF17243B))
    }
    Pill(label, fg, bg)
}

@Composable
private fun FlowPane() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val state = Studio.runState
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SparkCard {
                Text(Studio.active?.title ?: "No active production", fontWeight = FontWeight.Bold)
                Text(Studio.active?.let { it.lang + " · " + it.output } ?: "Create a project to start its workflow.", color = Muted, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Live task monitor", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    RunBadge(state)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text(Studio.message, color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(when (state) { "running" -> "…"; "success" -> "100%"; else -> "0%" }, fontWeight = FontWeight.Bold)
                }
                if (state == "running") {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(10.dp)),
                        color = SparkCyan, trackColor = Color(0xFF1A2940))
                } else {
                    LinearProgressIndicator(progress = { if (state == "success") 1f else 0f },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(10.dp)),
                        color = SparkCyan, trackColor = Color(0xFF1A2940))
                }
                Text(when (state) {
                    "running" -> "The AI request is in progress. The moving bar means it's still working, not an exact percentage."
                    "success" -> "Production brief received. Stages below show what's done."
                    "failed" -> "The request stopped with an error. Your project is saved; you can retry."
                    else -> "The monitor updates when SPARK starts or finishes an AI request."
                }, color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(progress = { Studio.stage / 5f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(10.dp)),
                    color = SparkPurple, trackColor = Color(0xFF1A2940))
                Studio.stages.forEachIndexed { i, s ->
                    val done = i < Studio.stage
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(if (done) Color(0xFF4DE5C1) else Color(0xFF42516C)))
                        Text("  " + s + if (i >= 2) "  (Phase 2)" else "", color = if (done) Color(0xFFBDF9EE) else Muted, fontSize = 12.sp)
                    }
                }
            }
        }
        item {
            SparkCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("AI production output", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Pill(when (state) { "running" -> "GENERATING"; "success" -> "PLAN READY"; "failed" -> "ERROR"; else -> "WAITING" })
                }
                if (Studio.output.isNotBlank()) {
                    SelectionContainer {
                        Text(Studio.output, fontSize = 13.sp, lineHeight = 21.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(FieldBg).padding(12.dp))
                    }
                } else Text(if (state == "running") "Connecting to SPARK AI…" else "Nothing yet.", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val p = Studio.active
                    if (state == "failed" && p != null) GradientButton("Retry") { Studio.build(ctx, p) }
                    if (Studio.output.isNotBlank() && state == "success") {
                        OutlinedButton(onClick = { clip.setText(AnnotatedString(Studio.output)) }) { Text("Copy") }
                        OutlinedButton(onClick = { Speaker.speak(ctx, Studio.output.take(3500), Prefs.replyVoice(ctx)) }) { Text("Read aloud") }
                        TextButton(onClick = { Speaker.stop() }) { Text("Stop") }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun ProjectsPane(onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val list = remember(Studio.tick) { StudioStore.all(ctx).reversed() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (list.isEmpty()) item { SparkCard { Text("No saved projects yet. Start with your first idea.", color = Muted) } }
        items(list, key = { it.id }) { p ->
            SparkCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Pill(p.status)
                }
                Text(p.lang + " · " + p.output + " · " + p.date, color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { Studio.open(p); onOpen() }) { Text("Open") }
                    OutlinedButton(onClick = { Studio.build(ctx, p); onOpen() }) { Text(if (p.plan.isBlank()) "Build" else "Rebuild") }
                    TextButton(onClick = { StudioStore.delete(ctx, p.id); Studio.tick++ }) { Text("Delete", color = Color(0xFFFFC0D5)) }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}
