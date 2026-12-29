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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nik.spark.brain.LocalLlm
import com.nik.spark.brain.SparkBrain
import com.nik.spark.core.Prefs
import com.nik.spark.service.SparkListenerService
import com.nik.spark.voice.KokoroTts
import com.nik.spark.voice.Speaker
import com.nik.spark.voice.VoskModels

private val quickPrompts = listOf(
    "🔦 Torch on / off" to "torch",
    "☀️ Plan my day" to "Give me my daily briefing",
    "📖 Tell a story" to "Tell me a short story",
    "💧 I drank water" to "I just drank a glass of water",
    "🕘 Punch in" to "Punch in",
    "🏁 Punch out" to "Punch out",
    "😄 Joke" to "Tell me a joke",
    "🆘 SOS" to "Emergency, I need help",
    "⏹ Stop" to "stop"
)

@Composable
fun AssistantScreen(brain: SparkBrain, onOpenDownloads: () -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    var input by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val msgs = SparkBus.messages
    val listState = rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1) }
    val missing = remember {
        listOfNotNull(
            if (!VoskModels.isReady(ctx)) "\"Hey Spark\" wake word" else null,
            if (!KokoroTts.isReady(ctx)) "human voices" else null,
            if (!LocalLlm.isReady(ctx)) "offline brain" else null
        )
    }

    fun say(out: SparkBrain.Out) {
        if (out.resume) { SparkBus.setOrb(OrbState.SPEAKING); Speaker.resume(ctx) { SparkBus.setOrb(OrbState.IDLE) }; return }
        SparkBus.add(false, out.reply)
        if (!Prefs.soundOn(ctx) || Prefs.mode(ctx) == "SILENT") { SparkBus.setOrb(if (out.alert) OrbState.ALERT else OrbState.IDLE); return }
        SparkBus.setOrb(if (out.alert) OrbState.ALERT else OrbState.SPEAKING)
        Speaker.speak(ctx, out.reply, Prefs.replyVoice(ctx), out.style) { if (!out.alert) SparkBus.setOrb(OrbState.IDLE) }
    }

    fun send(t: String) {
        val text = t.trim()
        if (text.isEmpty()) return
        Speaker.stop(keepRemaining = true)
        SparkBus.add(true, text)
        SparkBus.setOrb(OrbState.THINKING)
        brain.handleText(text, false) { say(it) }
    }

    val sysMic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val heard = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (heard != null) send(heard) else SparkBus.setOrb(OrbState.IDLE)
    }
    val onMic = {
        Speaker.stop(keepRemaining = true)
        if (VoskModels.isReady(ctx) && SparkListenerService.running) {
            SparkListenerService.listenNow(ctx)
        } else {
            SparkBus.setOrb(OrbState.LISTENING)
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            try { sysMic.launch(i) } catch (e: ActivityNotFoundException) { SparkBus.setOrb(OrbState.IDLE) }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).imePadding()) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            SparkOrb(SparkBus.orb, Modifier.size(190.dp))
        }
        Text(SparkBus.orb.label, color = SparkBus.orb.color, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        val cap = SparkBus.caption
        Text(
            if (cap.isNotBlank()) "“$cap”" else SparkBus.status.ifBlank { " " },
            color = if (cap.isNotBlank()) SparkText else Muted, fontSize = if (cap.isNotBlank()) 15.sp else 11.sp,
            fontStyle = if (cap.isNotBlank()) FontStyle.Italic else FontStyle.Normal, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
        )
        if (missing.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            SparkCard {
                Text("Finish setup for offline SPARK", fontWeight = FontWeight.Bold)
                Text("Download: " + missing.joinToString(", "), color = Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientButton("Open Downloads", onClick = onOpenDownloads)
                    if (Prefs.geminiKey(ctx).isBlank()) GradientButton("Settings", onClick = onOpenSettings)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(msgs) { m -> Bubble(m) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.AutoAwesome, "Quick actions", tint = SparkPurple) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    quickPrompts.forEach { (label, prompt) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; send(prompt) })
                    }
                }
            }
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("Message SPARK…") }, maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = FieldBg, unfocusedContainerColor = FieldBg,
                    focusedBorderColor = SparkCyan, unfocusedBorderColor = Color(0xFF30425F)),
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

@Composable
fun Bubble(m: ChatMsg) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (m.fromUser) SparkDeep else Color(0xFF14203A),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, if (m.fromUser) SparkCyan.copy(alpha = 0.3f) else Line),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(m.text, Modifier.padding(horizontal = 15.dp, vertical = 12.dp), color = SparkText, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
}
