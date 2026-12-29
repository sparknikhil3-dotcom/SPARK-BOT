package com.nik.spark.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nik.spark.brain.GeminiBrain
import com.nik.spark.brain.GeminiHttp
import com.nik.spark.core.Prefs
import com.nik.spark.device.SosManager
import com.nik.spark.reminders.Messages
import com.nik.spark.reminders.ReminderType
import com.nik.spark.reminders.SpeakService
import com.nik.spark.service.SparkListenerService
import com.nik.spark.voice.AiVoices
import com.nik.spark.voice.Speaker
import com.nik.spark.voice.VoskModels
import com.nik.spark.work.WifiHelper
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var testMsg by remember { mutableStateOf("") }
    var modelReady by remember { mutableStateOf(VoskModels.isReady(ctx)) }
    var dl by remember { mutableIntStateOf(if (VoskModels.downloading) 0 else -1) }
    var dlMsg by remember { mutableStateOf("") }
    var aiVoice by remember { mutableStateOf(Prefs.getBool(ctx, "ai_voice_on", true)) }
    var continuous by remember { mutableStateOf(Prefs.getBool(ctx, "continuous", true)) }
    var mode by remember { mutableStateOf(Prefs.mode(ctx)) }
    var office by remember { mutableStateOf(Prefs.officeSsid(ctx)) }
    var vt by remember { mutableIntStateOf(0) }
    var deviceVoices by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(Unit) {
        repeat(6) {
            deviceVoices = Speaker.deviceVoices(ctx)
            if (deviceVoices.isNotEmpty()) return@LaunchedEffect
            delay(700)
        }
    }
    val aiOptions = remember { AiVoices.options() }
    val name = Prefs.name(ctx)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Eyebrow("CONTROL CENTRE")
            Hero("", "Settings")
        }

        // ---------------- AI brain
        item {
            SparkCard {
                Text("🧠 AI brain (Gemini)", fontWeight = FontWeight.Bold)
                PrefField("Gemini API key", Prefs.geminiKey(ctx), password = true) { Prefs.putString(ctx, "gemini_key", it.trim()) }
                Text("Free key: aistudio.google.com → Get API key. It's stored only on this phone. Never put it on GitHub.",
                    color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GradientButton("Test connection") {
                        testMsg = "Testing…"
                        Thread {
                            val r = try { "✅ " + GeminiHttp.ask(ctx, "Reply with exactly: SPARK brain online.", timeoutMs = 30_000) }
                                    catch (e: Exception) { "❌ " + (e.message ?: "failed") }
                            main.post { testMsg = r }
                        }.start()
                    }
                    TextButton(onClick = { GeminiBrain.clearHistory(); toast(ctx, "Conversation reset") }) { Text("Reset chat") }
                }
                if (testMsg.isNotBlank()) Text(testMsg, fontSize = 12.sp)
                PrefField("Model (default gemini-2.5-flash)", Prefs.getString(ctx, "gemini_model")) { Prefs.putString(ctx, "gemini_model", it.trim()) }
            }
        }

        // ---------------- Wake word
        item {
            SparkCard {
                Text("🎙 \"Hey Spark\" (offline wake word)", fontWeight = FontWeight.Bold)
                Text(if (modelReady) "✅ Model installed. The mic stays open in one stream, so there are no on/off beeps."
                     else "Download once (~36 MB, Wi-Fi recommended). After that, \"Hey Spark\" works offline.",
                    color = Muted, fontSize = 12.sp)
                if (!modelReady) {
                    GradientButton(if (dl >= 0) "Downloading… $dl%" else "Download wake-word model", Modifier.fillMaxWidth(), enabled = dl < 0) {
                        dl = 0
                        VoskModels.download(ctx,
                            onProgress = { p -> main.post { dl = p } },
                            onDone = { ok, msg -> main.post {
                                dl = -1; dlMsg = msg; modelReady = ok
                                if (ok) SparkListenerService.restart(ctx)
                            } })
                    }
                    if (dl >= 0) LinearProgressIndicator(progress = { dl / 100f }, modifier = Modifier.fillMaxWidth(), color = SparkCyan)
                }
                if (dlMsg.isNotBlank()) Text(dlMsg, fontSize = 12.sp)
                ToggleRow("Keep talking without repeating \"Hey Spark\"", continuous) { continuous = it; Prefs.putBool(ctx, "continuous", it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { SparkListenerService.stop(ctx); main.postDelayed({ SparkListenerService.start(ctx) }, 600) }) { Text("Restart listening") }
                    OutlinedButton(onClick = { SparkListenerService.stop(ctx) }) { Text("Turn off") }
                }
                Text("Android shows a green mic dot while SPARK listens. That's normal.", color = Muted, fontSize = 11.sp)
            }
        }

        // ---------------- Voices
        item {
            SparkCard {
                Text("🗣 Voices", fontWeight = FontWeight.Bold)
                ToggleRow("Natural AI voices (needs internet; phone voice offline)", aiVoice) { aiVoice = it; Prefs.putBool(ctx, "ai_voice_on", it) }
                val reply = remember(vt) { Prefs.replyVoice(ctx) }
                VoicePicker("SPARK's voice", reply, aiOptions, { Prefs.putString(ctx, "reply_voice", it); vt++ }) {
                    Speaker.speak(ctx, "Hi $name, I'm SPARK. This is how I sound.", Prefs.replyVoice(ctx))
                }
                val dev = remember(vt) { Prefs.deviceVoice(ctx) }
                VoicePicker("Phone voice", dev, listOf("" to "System default") + deviceVoices.map { it to it },
                    { Prefs.putString(ctx, "device_voice", it); vt++ }) {
                    Speaker.speak(ctx, "Hi $name, this is my offline phone voice.", AiVoices.DEVICE)
                }
                Text("Reminder voices", color = SparkCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        items(ReminderType.entries.toList()) { t ->
            val cur = remember(vt) { Messages.voiceId(ctx, t) }
            VoicePicker("  " + t.label, cur, aiOptions, { Messages.setVoiceId(ctx, t, it); vt++ }) {
                SpeakService.say(ctx, Messages.build(ctx, t, "a test reminder"), t)
            }
        }

        // ---------------- You
        item {
            SparkCard {
                Text("👤 You", fontWeight = FontWeight.Bold)
                PrefField("Your name", Prefs.name(ctx)) { Prefs.putString(ctx, "name", it) }
                Text("Personality", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("JARVIS" to "Jarvis", "BUDDY" to "Buddy", "SILENT" to "Silent").forEach { (k, l) ->
                        FilterChip(selected = mode == k, onClick = { mode = k; Prefs.putString(ctx, "mode", k) }, label = { Text(l) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF14334B), selectedLabelColor = SparkCyan))
                    }
                }
                val mem = Prefs.getString(ctx, "memory")
                Text("What SPARK remembers: " + mem.replace("\n", "; ").ifBlank { "nothing yet" }, color = Muted, fontSize = 12.sp)
                TextButton(onClick = { Prefs.putString(ctx, "memory", ""); toast(ctx, "Memory cleared") }) { Text("Clear memory") }
            }
        }

        // ---------------- Work & safety
        item {
            SparkCard {
                Text("🛡 Work and safety", fontWeight = FontWeight.Bold)
                OutlinedTextField(office, { office = it; Prefs.putString(ctx, "office_ssid", it) }, Modifier.fillMaxWidth(),
                    label = { Text("Office Wi-Fi name") }, singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                TextButton(onClick = { office = WifiHelper.currentSsid(ctx); Prefs.putString(ctx, "office_ssid", office) }) {
                    Text("Use the Wi-Fi I'm connected to now")
                }
                PrefField("Emergency contact number", Prefs.emergencyNumber(ctx), KeyboardType.Phone) { Prefs.putString(ctx, "sos_number", it) }
                PrefField("Trusted contacts (mom=+91..., dad=+91...)", Prefs.getString(ctx, "favs")) { Prefs.putString(ctx, "favs", it) }
                PrefField("Daily water goal (glasses)", Prefs.waterGoal(ctx).toString(), KeyboardType.Number) { v ->
                    v.toIntOrNull()?.let { Prefs.putInt(ctx, "water_goal", it.coerceIn(1, 30)) }
                }
                OutlinedButton(onClick = { SosManager.stop(ctx) }) { Text("Stop SOS") }
            }
        }

        // ---------------- OnePlus
        item {
            SparkCard {
                Text("📱 OnePlus 9R: keep SPARK alive", fontWeight = FontWeight.Bold)
                Text("1. Battery optimisation → SPARK → Don't optimise\n" +
                     "2. App info → Battery → Allow background activity\n" +
                     "3. Settings → Battery → More settings → turn off Sleep standby optimisation\n" +
                     "4. Recent apps → SPARK card ⋮ → Lock",
                    color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                SettingButton("1. Don't optimise battery for SPARK") { openBattery(ctx) }
                SettingButton("2. App info (background activity, notifications)") {
                    open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx)))
                }
                SettingButton("Allow exact alarms") {
                    if (Build.VERSION.SDK_INT >= 31) open(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(ctx)))
                }
                SettingButton("Set SPARK as digital assistant") { open(ctx, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                Text("Torch tile: pull down quick settings → pencil icon → drag \"SPARK Torch\" in.", color = Muted, fontSize = 11.sp)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = FieldBg, unfocusedContainerColor = FieldBg,
    focusedBorderColor = SparkCyan, unfocusedBorderColor = Color(0xFF30425F))

@Composable
private fun PrefField(
    label: String,
    initial: String,
    type: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    onChange: (String) -> Unit
) {
    var v by remember { mutableStateOf(initial) }
    OutlinedTextField(
        value = v, onValueChange = { v = it; onChange(it) }, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else type),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None
    )
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp)
        Switch(checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = SparkCyan, checkedTrackColor = Color(0xFF14334B)))
    }
}

@Composable
private fun VoicePicker(
    label: String,
    current: String,
    options: List<Pair<String, String>>,
    onPick: (String) -> Unit,
    onTest: () -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val curLabel = options.firstOrNull { it.first == current }?.second ?: current.ifBlank { "System default" }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.widthIn(max = 180.dp)) {
                Text(curLabel, maxLines = 1, fontSize = 12.sp)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 420.dp)) {
                options.forEach { (id, l) ->
                    DropdownMenuItem(text = { Text(l) }, onClick = { open = false; onPick(id) })
                }
            }
        }
        TextButton(onClick = onTest) { Text("Test") }
    }
}

@Composable
private fun SettingButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

private fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

private fun pkg(c: Context): Uri = Uri.parse("package:" + c.packageName)

private fun open(c: Context, i: Intent) {
    runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { toast(c, "Not available on this phone") }
}

@SuppressLint("BatteryLife")
private fun openBattery(c: Context) =
    open(c, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(c)))
