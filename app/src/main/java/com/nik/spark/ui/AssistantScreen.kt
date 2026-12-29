package com.nik.spark.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nik.spark.brain.SparkBrain
import com.nik.spark.core.Prefs
import com.nik.spark.service.SparkListenerService
import com.nik.spark.voice.Speaker
import com.nik.spark.voice.VoskModels

private val quickPrompts = listOf(
    "🔦 Torch" to "torch",
    "☀️ Plan my day" to "Give me my daily briefing and plan my day",
    "📖 Story" to "Tell me a short story",
    "💧 Drank water" to "I just drank a glass of water",
    "🕘 Punch in" to "Punch in",
    "😄 Joke" to "Tell me a joke",
    "🆘 SOS" to "Emergency, I need help",
    "⏹ Stop" to "stop"
)

@Composable
fun AssistantScreen(brain: SparkBrain, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    var input by remember { mutableStateOf("") }
    val msgs = SparkBus.messages
    val listState = rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1) }
    val needKey = remember { Prefs.geminiKey(ctx).isBlank() }
    val needModel = remember { !VoskModels.isReady(ctx) }

    fun say(out: SparkBrain.Out) {
        SparkBus.add(false, out.reply)
        if (Prefs.mode(ctx) == "SILENT") { SparkBus.setOrb(if (out.alert) OrbState.ALERT else OrbState.IDLE); return }
        SparkBus.setOrb(if (out.alert) OrbState.ALERT else OrbState.SPEAKING)
        Speaker.speak(ctx, out.reply, Prefs.replyVoice(ctx), out.style) {
            if (!out.alert) SparkBus.setOrb(OrbState.IDLE)
        }
    }

    fun send(t: String) {
        val text = t.trim()
        if (text.isEmpty()) return
        SparkBus.add(true, text)
        SparkBus.setOrb(OrbState.THINKING)
        brain.handleText(text, false) { say(it) }
    }

    val sysMic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val heard = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (heard != null) send(heard) else SparkBus.setOrb(OrbState.IDLE)
    }
    val onMic = {
        Speaker.stop()
        if (VoskModels.isReady(ctx) && SparkListenerService.running) {
            SparkListenerService.listenNow(ctx)
        } else {
            SparkBus.setOrb(OrbState.LISTENING)
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to SPARK")
            try { sysMic.launch(i) } catch (e: ActivityNotFoundException) { SparkBus.setOrb(OrbState.IDLE) }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(10.dp))
        Eyebrow("SPARK INTELLIGENCE")
        Hero("Hey ${Prefs.name(ctx)}, ", "I'm listening.")
        if (needKey || needModel) {
            Spacer(Modifier.height(8.dp))
            SparkCard {
                Text("Finish setup", fontWeight = FontWeight.Bold)
                if (needKey) Text("• Add your Gemini API key: makes SPARK a full AI assistant with natural voices", color = Muted, fontSize = 12.sp)
                if (needModel) Text("• Download the offline wake-word model: smooth \"Hey Spark\" with no mic beeps", color = Muted, fontSize = 12.sp)
                GradientButton("Open Settings", onClick = onOpenSettings)
            }
        }
        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            SparkOrb(SparkBus.orb, Modifier.size(170.dp))
        }
        Text(SparkBus.orb.label, color = SparkBus.orb.color, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        if (SparkBus.status.isNotBlank()) Text(SparkBus.status, color = Muted, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            items(quickPrompts) { (label, prompt) ->
                AssistChip(onClick = { send(prompt) }, label = { Text(label) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = SparkPanel, labelColor = SparkText),
                    border = BorderStroke(1.dp, Line))
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(msgs) { m -> Bubble(m) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("Message SPARK… any language") }, maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = FieldBg, unfocusedContainerColor = FieldBg,
                    focusedBorderColor = SparkCyan, unfocusedBorderColor = Color30),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input); input = "" })
            )
            IconButton(onClick = onMic) { Icon(Icons.Filled.Mic, contentDescription = "Speak", tint = SparkCyan) }
            IconButton(onClick = { send(input); input = "" }) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = SparkPurple)
            }
        }
    }
}

private val Color30 = androidx.compose.ui.graphics.Color(0xFF30425F)

@Composable
fun Bubble(m: ChatMsg) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (m.fromUser) SparkDeep else Color17,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, if (m.fromUser) SparkCyan.copy(alpha = 0.33f) else Line),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Text(m.text, Modifier.padding(horizontal = 13.dp, vertical = 10.dp), color = SparkText, fontSize = 14.sp)
        }
    }
}

private val Color17 = androidx.compose.ui.graphics.Color(0xFF17243B)
