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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.nik.spark.brain.LocalLlm
import com.nik.spark.core.Prefs
import com.nik.spark.device.SosManager
import com.nik.spark.reminders.Messages
import com.nik.spark.reminders.ReminderType
import com.nik.spark.reminders.SpeakService
import com.nik.spark.service.SparkListenerService
import com.nik.spark.voice.AiVoices
import com.nik.spark.voice.Speaker
import com.nik.spark.work.WifiHelper
import kotlinx.coroutines.delay

@Composable
private fun chip() = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF14334B), selectedLabelColor = SparkCyan)

@Composable
fun SettingsScreen(onOpenDownloads: () -> Unit) {
    val ctx = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var openSec by remember { mutableStateOf("brain") }
    var testMsg by remember { mutableStateOf("") }
    var vt by remember { mutableIntStateOf(0) }
    var deviceVoices by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(Unit) {
        repeat(6) {
            deviceVoices = Speaker.deviceVoices(ctx)
            if (deviceVoices.isNotEmpty()) return@LaunchedEffect
            delay(700)
        }
    }
    val opts = remember { AiVoices.options() }
    val name = Prefs.name(ctx)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Eyebrow("CONTROL CENTRE"); Hero("", "Settings"); Spacer(Modifier.height(4.dp)) }

        item {
            Section("🧠  AI brain", "brain", openSec, { openSec = it }) {
                var mode by remember { mutableStateOf(Prefs.brainMode(ctx)) }
                Text("How SPARK thinks", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(mode == "OFFLINE_FIRST", { mode = "OFFLINE_FIRST"; Prefs.putString(ctx, "brain_mode", mode) },
                        { Text("Offline first ⭐") }, colors = chip())
                    FilterChip(mode == "ONLINE_FIRST", { mode = "ONLINE_FIRST"; Prefs.putString(ctx, "brain_mode", mode) },
                        { Text("Gemini first") }, colors = chip())
                }
                Text(if (mode == "OFFLINE_FIRST") "SPARK's own brain answers on the phone. Gemini only helps when it's needed."
                     else "Gemini answers when online; SPARK's own brain takes over without internet.", color = Muted, fontSize = 12.sp)
                var lb by remember { mutableStateOf(Prefs.getString(ctx, "local_brain", "brain_qwen")) }
                Text("Offline brain", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(lb == "brain_qwen", { lb = "brain_qwen"; Prefs.putString(ctx, "local_brain", lb); LocalLlm.reset() }, { Text("Qwen (fast)") }, colors = chip())
                    FilterChip(lb == "brain_gemma", { lb = "brain_gemma"; Prefs.putString(ctx, "local_brain", lb); LocalLlm.reset() }, { Text("Gemma") }, colors = chip())
                }
                TextButton(onClick = onOpenDownloads) { Text("Open Downloads →") }
                var gs by remember { mutableStateOf(Prefs.getBool(ctx, "gemini_speech", true)) }
                ToggleRow("Understand Telugu / Hindi speech with Gemini when online", gs) { gs = it; Prefs.putBool(ctx, "gemini_speech", it) }
                PrefField("Gemini API key", Prefs.geminiKey(ctx), hidden = true) { Prefs.putString(ctx, "gemini_key", it.trim()) }
                PrefField("Gemini model (empty = gemini-2.5-flash)", Prefs.getString(ctx, "gemini_model")) { Prefs.putString(ctx, "gemini_model", it.trim()) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GradientButton("Test Gemini") {
                        testMsg = "Testing…"
                        Thread {
                            val r = try { "✅ " + GeminiHttp.ask(ctx, "Reply with exactly: brain online.", timeoutMs = 30_000) }
                                    catch (e: Exception) { "❌ " + (e.message ?: "failed") }
                            main.post { testMsg = r }
                        }.start()
                    }
                    OutlinedButton(onClick = {
                        testMsg = "Thinking offline…"
                        Thread {
                            val r = LocalLlm.ask(ctx, "Say hello to $name in one short sentence.")
                            main.post { testMsg = if (r != null) "✅ Offline: $r" else "❌ Offline brain not downloaded or failed (see Problem log)" }
                        }.start()
                    }) { Text("Test offline") }
                }
                if (testMsg.isNotBlank()) Text(testMsg, fontSize = 12.sp)
                PrefField("Hugging Face token (only for Gemma)", Prefs.hfToken(ctx), hidden = true) { Prefs.putString(ctx, "hf_token", it.trim()) }
                TextButton(onClick = { GeminiBrain.clearHistory(); LocalLlm.clear(); toast(ctx, "Conversation reset") }) { Text("Reset conversation") }
            }
        }

        item {
            Section("🗣  Voice & sound", "voice", openSec, { openSec = it }) {
                ToggleRow("🔊 Sound (off = replies only as messages)", SparkBus.soundOn) { SparkBus.setSound(ctx, it) }
                var mr by remember { mutableStateOf(Prefs.muteReminders(ctx)) }
                ToggleRow("Also mute reminders when sound is off", mr) { mr = it; Prefs.putBool(ctx, "mute_reminders", it) }
                Text("SOS always makes sound.", color = Muted, fontSize = 11.sp)
                val reply = remember(vt) { Prefs.replyVoice(ctx) }
                Text("SPARK's voice", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(reply == AiVoices.HEART, { Prefs.putString(ctx, "reply_voice", AiVoices.HEART); vt++ }, { Text("💗 Heart (female)") }, colors = chip())
                    FilterChip(reply == AiVoices.MICHAEL, { Prefs.putString(ctx, "reply_voice", AiVoices.MICHAEL); vt++ }, { Text("🙂 Michael (male)") }, colors = chip())
                }
                VoicePicker("More voices", reply, opts, { Prefs.putString(ctx, "reply_voice", it); vt++ }) {
                    Speaker.speak(ctx, "Hi $name! This is how I sound. Hope you like it.", Prefs.replyVoice(ctx))
                }
                var fast by remember { mutableStateOf(Prefs.getBool(ctx, "fast_short", false)) }
                ToggleRow("Instant phone voice for very short replies", fast) { fast = it; Prefs.putBool(ctx, "fast_short", it) }
                var ai by remember { mutableStateOf(Prefs.getBool(ctx, "ai_voice_on", true)) }
                ToggleRow("Allow ☁️ online Gemini voices", ai) { ai = it; Prefs.putBool(ctx, "ai_voice_on", it) }
                val dev = remember(vt) { Prefs.deviceVoice(ctx) }
                VoicePicker("📱 Phone voice (Telugu)", dev, listOf("" to "System default") + deviceVoices.map { it to it },
                    { Prefs.putString(ctx, "device_voice", it); vt++ }) {
                    Speaker.speak(ctx, "Hi $name, this is the phone voice.", AiVoices.DEVICE)
                }
                Text("Reminder voices", color = SparkCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                ReminderType.entries.forEach { t ->
                    val cur = remember(vt) { Messages.voiceId(ctx, t) }
                    VoicePicker(t.label, cur, opts, { Messages.setVoiceId(ctx, t, it); vt++ }) {
                        SpeakService.say(ctx, Messages.build(ctx, t, "a test reminder"), t)
                    }
                }
            }
        }

        item {
            Section("🎙  \"Hey Spark\"", "wake", openSec, { openSec = it }) {
                var sens by remember { mutableFloatStateOf(Prefs.wakeSensitivity(ctx).toFloat()) }
                Text("Wake-word sensitivity: ${sens.toInt()} / 10", fontSize = 13.sp)
                Slider(value = sens, onValueChange = { sens = it }, valueRange = 1f..10f, steps = 8,
                    onValueChangeFinished = { Prefs.putInt(ctx, "wake_sens", sens.toInt()) },
                    colors = SliderDefaults.colors(thumbColor = SparkCyan, activeTrackColor = SparkCyan))
                Text("Lower = TV and other people won't wake SPARK. Higher = wakes even when you speak softly.", color = Muted, fontSize = 12.sp)
                var words by remember { mutableStateOf(Prefs.getString(ctx, "wake_words", Prefs.DEFAULT_WAKE)) }
                OutlinedTextField(words, { words = it }, Modifier.fillMaxWidth(),
                    label = { Text("Wake words (separate with commas)") }, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GradientButton("Save & restart") {
                        Prefs.putString(ctx, "wake_words", words)
                        SparkListenerService.stop(ctx); main.postDelayed({ SparkListenerService.start(ctx) }, 700)
                        toast(ctx, "Wake words saved")
                    }
                    TextButton(onClick = { words = Prefs.DEFAULT_WAKE }) { Text("Reset") }
                }
                Text("Tip: 2-word phrases work best. Close sounds like \"spaark\" or \"spark key\" also count.", color = Muted, fontSize = 11.sp)
                Text("Live test: speak and watch", color = SparkCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("SPARK hears: " + SparkBus.hearing.ifBlank { "…" }, fontSize = 13.sp)
                LinearProgressIndicator(progress = { SparkBus.micLevel }, modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = SparkCyan, trackColor = Color(0xFF1A2940))
                Text("Last wake: " + SparkBus.lastWake.ifBlank { "not yet" }, color = Muted, fontSize = 12.sp)
                Text("The bar should jump when you talk. If it barely moves, try another mic mode below.", color = Muted, fontSize = 11.sp)
                var mic by remember { mutableStateOf(Prefs.micMode(ctx)) }
                Text("Mic mode", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("STANDARD" to "Standard ⭐", "ECHO" to "Echo-cancel", "RAW" to "Raw mic").forEach { (k, l) ->
                        FilterChip(mic == k, {
                            mic = k; Prefs.putString(ctx, "mic_mode", k)
                            SparkListenerService.stop(ctx); main.postDelayed({ SparkListenerService.start(ctx) }, 700)
                        }, { Text(l, fontSize = 12.sp) }, colors = chip())
                    }
                }
                var chime by remember { mutableStateOf(Prefs.getBool(ctx, "wake_chime", true)) }
                ToggleRow("Short chime + vibration when SPARK wakes", chime) { chime = it; Prefs.putBool(ctx, "wake_chime", it) }
                var cont by remember { mutableStateOf(Prefs.getBool(ctx, "continuous", true)) }
                ToggleRow("Keep talking without repeating \"Hey Spark\"", cont) { cont = it; Prefs.putBool(ctx, "continuous", it) }
                Text("While SPARK talks, say \"Hey Spark…\" to interrupt, or \"stop\".", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { SparkListenerService.stop(ctx); main.postDelayed({ SparkListenerService.start(ctx) }, 600) }) { Text("Restart listening") }
                    OutlinedButton(onClick = { SparkListenerService.stop(ctx) }) { Text("Turn off") }
                }
            }
        }

        item {
            Section("👤  You", "you", openSec, { openSec = it }) {
                PrefField("Your name", Prefs.name(ctx)) { Prefs.putString(ctx, "name", it) }
                var mode by remember { mutableStateOf(Prefs.mode(ctx)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("JARVIS" to "Jarvis", "BUDDY" to "Buddy", "SILENT" to "Text only").forEach { (k, l) ->
                        FilterChip(mode == k, { mode = k; Prefs.putString(ctx, "mode", k) }, { Text(l) }, colors = chip())
                    }
                }
                Text("SPARK remembers: " + Prefs.getString(ctx, "memory").replace("\n", "; ").ifBlank { "nothing yet" }, color = Muted, fontSize = 12.sp)
                TextButton(onClick = { Prefs.putString(ctx, "memory", ""); toast(ctx, "Memory cleared") }) { Text("Clear memory") }
            }
        }

        item {
            Section("🛡  Work & safety", "work", openSec, { openSec = it }) {
                var office by remember { mutableStateOf(Prefs.officeSsid(ctx)) }
                OutlinedTextField(office, { office = it; Prefs.putString(ctx, "office_ssid", it) }, Modifier.fillMaxWidth(),
                    label = { Text("Office Wi-Fi name") }, singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                TextButton(onClick = { office = WifiHelper.currentSsid(ctx); Prefs.putString(ctx, "office_ssid", office) }) { Text("Use the Wi-Fi I'm on now") }
                PrefField("Emergency contact number", Prefs.emergencyNumber(ctx), KeyboardType.Phone) { Prefs.putString(ctx, "sos_number", it) }
                PrefField("Trusted contacts (mom=+91..., dad=+91...)", Prefs.getString(ctx, "favs")) { Prefs.putString(ctx, "favs", it) }
                PrefField("Daily water goal (glasses)", Prefs.waterGoal(ctx).toString(), KeyboardType.Number) { v ->
                    v.toIntOrNull()?.let { Prefs.putInt(ctx, "water_goal", it.coerceIn(1, 30)) }
                }
                OutlinedButton(onClick = { SosManager.stop(ctx) }) { Text("Stop SOS") }
            }
        }

        item {
            Section("📱  OnePlus 9R setup", "phone", openSec, { openSec = it }) {
                Text("1. Battery optimisation → SPARK → Don't optimise\n2. App info → Battery → Allow background activity\n" +
                    "3. Battery → More settings → turn off Sleep standby optimisation\n4. Recent apps → SPARK card ⋮ → Lock\n" +
                    "5. Long-press home screen → Widgets → SPARK", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
                SettingButton("Don't optimise battery for SPARK") { open(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(ctx))) }
                SettingButton("App info (background, notifications)") { open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx))) }
                SettingButton("Allow exact alarms") { if (Build.VERSION.SDK_INT >= 31) open(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(ctx))) }
                SettingButton("Set SPARK as digital assistant") { open(ctx, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                Text("SPARK 3.1 · created by KV Nikhil @nikhikvk", color = Muted, fontSize = 11.sp)
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun Section(title: String, id: String, open: String, onOpen: (String) -> Unit, content: @Composable () -> Unit) {
    SparkCard {
        Row(Modifier.fillMaxWidth().clickable { onOpen(if (open == id) "" else id) }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(if (open == id) "▴" else "▾", color = SparkCyan, fontSize = 18.sp)
        }
        AnimatedVisibility(open == id) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) { content() }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = FieldBg, unfocusedContainerColor = FieldBg,
    focusedBorderColor = SparkCyan, unfocusedBorderColor = Color(0xFF30425F))

@Composable
private fun PrefField(label: String, initial: String, type: KeyboardType = KeyboardType.Text, hidden: Boolean = false, onChange: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    OutlinedTextField(
        value = v, onValueChange = { v = it; onChange(it) }, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = if (hidden) KeyboardType.Password else type),
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None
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
private fun VoicePicker(label: String, current: String, options: List<Pair<String, String>>, onPick: (String) -> Unit, onTest: () -> Unit) {
    var openMenu by remember { mutableStateOf(false) }
    val curLabel = options.firstOrNull { it.first == current }?.second ?: current.ifBlank { "System default" }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp)
        Box {
            OutlinedButton(onClick = { openMenu = true }, modifier = Modifier.widthIn(max = 180.dp)) {
                Text(curLabel, maxLines = 1, fontSize = 12.sp)
            }
            DropdownMenu(expanded = openMenu, onDismissRequest = { openMenu = false }, modifier = Modifier.heightIn(max = 420.dp)) {
                options.forEach { (id, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { openMenu = false; onPick(id) }) }
            }
        }
        TextButton(onClick = onTest) { Text("▶") }
    }
}

@Composable
private fun SettingButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

private fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

private fun pkg(c: Context): Uri = Uri.parse("package:" + c.packageName)

@SuppressLint("BatteryLife")
private fun open(c: Context, i: Intent) {
    runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { toast(c, "Not available on this phone") }
}
