package com.nik.spark.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nik.spark.brain.Cmd
import com.nik.spark.brain.CommandExecutor
import com.nik.spark.core.Prefs
import com.nik.spark.service.SparkListenerService
import com.nik.spark.voice.SparkVoice

class MainActivity : ComponentActivity() {
    private lateinit var voice: SparkVoice
    private lateinit var brain: CommandExecutor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voice = SparkVoice(this)
        brain = CommandExecutor(this)
        setContent { SparkTheme { SparkRoot(brain, voice) } }
    }

    override fun onDestroy() {
        voice.shutdown()
        super.onDestroy()
    }
}

private val RUNTIME_PERMS: Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    add(Manifest.permission.CALL_PHONE)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.SEND_SMS)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

data class ChatMsg(val fromUser: Boolean, val text: String)

private val quickActions: List<Pair<String, Cmd>> = listOf(
    "🔦 Torch" to Cmd.TorchToggle,
    "💧 Drank water" to Cmd.WaterDone,
    "🕘 Punch in" to Cmd.PunchIn,
    "🏁 Punch out" to Cmd.PunchOut,
    "☀️ Briefing" to Cmd.Briefing,
    "📖 Story" to Cmd.Story(null),
    "🎵 Music" to Cmd.PlayMusic,
    "🆘 SOS" to Cmd.Sos,
    "⏹ Stop" to Cmd.Stop
)

@Composable
fun SparkRoot(brain: CommandExecutor, voice: SparkVoice) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var orb by remember { mutableStateOf(OrbState.IDLE) }
    val messages = remember { mutableStateListOf(ChatMsg(false, "SPARK online. Welcome back, ${Prefs.name(ctx)}. Say \"Hey Spark\" or type below.")) }

    fun speak(r: CommandExecutor.Reply) {
        messages.add(ChatMsg(false, r.text))
        if (Prefs.mode(ctx) == "SILENT") { orb = if (r.alert) OrbState.ALERT else OrbState.IDLE; return }
        orb = if (r.alert) OrbState.ALERT else OrbState.SPEAKING
        voice.speak(r.text, r.style) { if (orb != OrbState.ALERT) orb = OrbState.IDLE }
    }

    fun send(text: String) {
        if (text.isBlank()) return
        messages.add(ChatMsg(true, text))
        orb = OrbState.THINKING
        brain.handle(text, false) { speak(it) }
    }

    fun quick(cmd: Cmd, label: String) {
        messages.add(ChatMsg(true, label))
        if (cmd == Cmd.Stop && orb == OrbState.ALERT) orb = OrbState.IDLE
        speak(brain.run(cmd))
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            SparkListenerService.start(ctx)
        }
    }
    LaunchedEffect(Unit) { permLauncher.launch(RUNTIME_PERMS) }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val heard = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (heard != null) send(heard) else orb = OrbState.IDLE
    }
    val onMic = {
        orb = OrbState.LISTENING
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to SPARK")
        try { micLauncher.launch(i) } catch (e: ActivityNotFoundException) { orb = OrbState.IDLE }
    }

    Scaffold(
        containerColor = SparkNavy,
        bottomBar = {
            NavigationBar(containerColor = SparkPanel) {
                listOf(
                    "SPARK" to Icons.Filled.AutoAwesome,
                    "Reminders" to Icons.Filled.Alarm,
                    "Punch" to Icons.Filled.Work,
                    "Settings" to Icons.Filled.Settings
                ).forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = label) }, label = { Text(label) })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(orb, messages, onSend = { send(it) }, onQuick = { c, l -> quick(c, l) }, onMic = onMic)
                1 -> RemindersScreen()
                2 -> PunchScreen(speak = { speak(it) })
                else -> SettingsScreen()
            }
        }
    }
}

@Composable
fun HomeScreen(
    orb: OrbState,
    messages: List<ChatMsg>,
    onSend: (String) -> Unit,
    onQuick: (Cmd, String) -> Unit,
    onMic: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            SparkOrb(orb, Modifier.size(190.dp))
        }
        Text(orb.label, color = orb.color, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            items(quickActions) { (label, cmd) ->
                AssistChip(onClick = { onQuick(cmd, label) }, label = { Text(label) })
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(messages) { m -> Bubble(m) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("Ask SPARK…") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend(input); input = "" })
            )
            IconButton(onClick = onMic) { Icon(Icons.Filled.Mic, contentDescription = "Speak", tint = SparkCyan) }
            IconButton(onClick = { onSend(input); input = "" }) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = SparkCyan)
            }
        }
    }
}

@Composable
fun Bubble(m: ChatMsg) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (m.fromUser) SparkDeep else SparkPanel,
            shape = RoundedCornerShape(16.dp),
            border = if (m.fromUser) null else BorderStroke(1.dp, SparkCyan.copy(alpha = 0.4f)),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Text(m.text, Modifier.padding(10.dp), color = SparkText)
        }
    }
}
