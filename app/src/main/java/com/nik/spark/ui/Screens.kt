package com.nik.spark.ui

import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nik.spark.brain.CommandExecutor
import com.nik.spark.core.Prefs
import com.nik.spark.device.SosManager
import com.nik.spark.reminders.Messages
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.reminders.ReminderType
import com.nik.spark.reminders.SpeakService
import com.nik.spark.service.SparkListenerService
import com.nik.spark.voice.VoiceStyle
import com.nik.spark.work.PunchManager
import com.nik.spark.work.WifiHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun fmtWhen(t: Long) = SimpleDateFormat("EEE d MMM, h:mm a", Locale.US).format(Date(t))

// ---------------------------------------------------------------- Reminders

@Composable
fun RemindersScreen() {
    val ctx = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val list = remember(refresh) { ReminderScheduler.all(ctx).sortedBy { it.at } }
    var waterEvery by remember { mutableIntStateOf(60) }

    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    fun pick(label: String, onPick: (Int, Int) -> Unit) {
        val now = Calendar.getInstance()
        TimePickerDialog(ctx, { _, h, m -> onPick(h, m); refresh++; toast("$label set") },
            now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false).show()
    }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionTitle("Spoken reminders") }
        item {
            SparkCard {
                Text("💧 Drink water", fontWeight = FontWeight.Bold)
                Text("Every $waterEvery minutes, 9 AM – 9 PM", color = Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(45, 60, 90).forEach { m ->
                        FilterChip(selected = waterEvery == m, onClick = { waterEvery = m }, label = { Text("$m min") })
                    }
                }
                Button(onClick = {
                    ReminderScheduler.series(ctx, ReminderType.WATER, waterEvery, 9, 21); refresh++; toast("Water reminders on")
                }) { Text("Start water reminders") }
            }
        }
        item { TimeCard("🕘 Punch in", "\"Hey Nik, make punch in.\"") { pick("Punch in") { h, m -> ReminderScheduler.daily(ctx, ReminderType.PUNCH_IN, h, m) } } }
        item { TimeCard("🏁 Punch out", "\"Hey Nik, shift is over. Make punch out.\"") { pick("Punch out") { h, m -> ReminderScheduler.daily(ctx, ReminderType.PUNCH_OUT, h, m) } } }
        item { TimeCard("⏰ Wake-up alarm", "Speaks the time and gets louder if you don't respond") { pick("Alarm") { h, m -> ReminderScheduler.daily(ctx, ReminderType.WAKE_UP, h, m) } } }
        item { TimeCard("💊 Medicine", "Daily, in a soft caring voice") { pick("Medicine") { h, m -> ReminderScheduler.daily(ctx, ReminderType.MEDICINE, h, m) } } }
        item { TimeCard("🍛 Lunch", "Meal reminder") { pick("Lunch") { h, m -> ReminderScheduler.daily(ctx, ReminderType.MEAL, h, m, "lunch") } } }
        item { TimeCard("☀️ Daily briefing", "Date, battery, water goal, usual punch time") { pick("Briefing") { h, m -> ReminderScheduler.daily(ctx, ReminderType.BRIEFING, h, m) } } }
        item {
            SparkCard {
                Text("👀 Eye and stretch breaks", fontWeight = FontWeight.Bold)
                Text("Eye break every 20 min, stretch every 50 min, 9 AM – 6 PM", color = Muted, fontSize = 13.sp)
                Button(onClick = {
                    ReminderScheduler.series(ctx, ReminderType.EYE_BREAK, 20, 9, 18)
                    ReminderScheduler.series(ctx, ReminderType.POSTURE, 50, 9, 18)
                    refresh++; toast("Break reminders on")
                }) { Text("Start break reminders") }
            }
        }
        item { SectionTitle("Active (${list.size})") }
        items(list, key = { it.code }) { r ->
            SparkCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.type.label + if (r.text.isNotBlank()) " · " + r.text else "", fontWeight = FontWeight.Bold)
                        val rep = when {
                            r.repeatMin >= 24 * 60 -> "daily"
                            r.repeatMin > 0 -> "every ${r.repeatMin} min"
                            else -> "once"
                        }
                        Text("Next: ${fmtWhen(r.at)} · $rep", color = Muted, fontSize = 12.sp)
                    }
                    IconButton(onClick = { ReminderScheduler.cancel(ctx, r.code); refresh++ }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeCard(title: String, subtitle: String, onSet: () -> Unit) {
    SparkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Muted, fontSize = 13.sp)
            }
            Button(onClick = onSet) { Text("Set time") }
        }
    }
}

// ---------------------------------------------------------------- Punch

@Composable
fun PunchScreen(speak: (CommandExecutor.Reply) -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val status = remember(tick) { PunchManager.status(ctx) }
    val log = remember(tick) { PunchManager.all(ctx).reversed().take(40) }
    val habit = remember(tick) { Prefs.getString(ctx, "habit_note") }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionTitle("Punch log") }
        item {
            SparkCard {
                Text(status)
                if (habit.isNotBlank()) Text(habit, color = SparkCyan, fontSize = 13.sp)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { speak(CommandExecutor.Reply(PunchManager.punch(ctx, "IN"), VoiceStyle.SMOOTH_AI)); tick++ },
                    modifier = Modifier.weight(1f).height(56.dp)) { Text("Punch in") }
                Button(onClick = { speak(CommandExecutor.Reply(PunchManager.punch(ctx, "OUT"), VoiceStyle.SMOOTH_AI)); tick++ },
                    modifier = Modifier.weight(1f).height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SparkPurple)) { Text("Punch out") }
            }
        }
        item {
            Text("SPARK keeps its own log with time, Wi-Fi and GPS as proof. You still punch in on your company system.",
                color = Muted, fontSize = 12.sp)
        }
        items(log) { e ->
            SparkCard {
                Text((if (e.type == "IN") "🟢 IN" else "🔴 OUT") + "  ·  " + fmtWhen(e.time))
                val gps = if (e.lat != null && e.lng != null) "  ·  📍 %.4f, %.4f".format(Locale.US, e.lat, e.lng) else ""
                Text("Wi-Fi: " + e.ssid.ifBlank { "—" } + gps, color = Muted, fontSize = 12.sp)
            }
        }
    }
}

// ---------------------------------------------------------------- Settings

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(Prefs.mode(ctx)) }
    var office by remember { mutableStateOf(Prefs.officeSsid(ctx)) }
    var voiceTick by remember { mutableIntStateOf(0) }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionTitle("You") }
        item { PrefField("Your name", Prefs.name(ctx)) { Prefs.putString(ctx, "name", it) } }

        item { SectionTitle("Personality") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("JARVIS" to "Jarvis", "BUDDY" to "Buddy", "SILENT" to "Silent").forEach { (key, label) ->
                    FilterChip(selected = mode == key, onClick = { mode = key; Prefs.putString(ctx, "mode", key) }, label = { Text(label) })
                }
            }
        }

        item { SectionTitle("Work and safety") }
        item {
            OutlinedTextField(office, { office = it; Prefs.putString(ctx, "office_ssid", it) }, Modifier.fillMaxWidth(),
                label = { Text("Office Wi-Fi name") }, singleLine = true)
        }
        item {
            TextButton(onClick = { office = WifiHelper.currentSsid(ctx); Prefs.putString(ctx, "office_ssid", office) }) {
                Text("Use the Wi-Fi I'm connected to now")
            }
        }
        item { PrefField("Emergency contact number", Prefs.emergencyNumber(ctx), KeyboardType.Phone) { Prefs.putString(ctx, "sos_number", it) } }
        item { PrefField("Trusted contacts (mom=+91..., dad=+91...)", Prefs.getString(ctx, "favs")) { Prefs.putString(ctx, "favs", it) } }
        item {
            PrefField("Daily water goal (glasses)", Prefs.waterGoal(ctx).toString(), KeyboardType.Number) { v ->
                v.toIntOrNull()?.let { Prefs.putInt(ctx, "water_goal", it.coerceIn(1, 30)) }
            }
        }

        item { SectionTitle("Reminder voices") }
        items(ReminderType.entries.filter { it != ReminderType.CUSTOM }) { t ->
            val current = remember(voiceTick) { Messages.style(ctx, t) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t.label, Modifier.weight(1f))
                OutlinedButton(onClick = {
                    val all = VoiceStyle.entries
                    Prefs.setVoiceFor(ctx, t.name, all[(current.ordinal + 1) % all.size].name)
                    voiceTick++
                }) { Text(current.label) }
                TextButton(onClick = { SpeakService.say(ctx, Messages.build(ctx, t, "a test"), current) }) { Text("Test") }
            }
        }

        item { SectionTitle("Smart chat (optional)") }
        item { Text("Any OpenAI-compatible service, or a local model server on your PC.", color = Muted, fontSize = 12.sp) }
        item { PrefField("AI base URL (e.g. https://api.openai.com/v1)", Prefs.getString(ctx, "llm_base")) { Prefs.putString(ctx, "llm_base", it.trim()) } }
        item { PrefField("Model (e.g. gpt-4o-mini)", Prefs.getString(ctx, "llm_model")) { Prefs.putString(ctx, "llm_model", it.trim()) } }
        item { PrefField("API key", Prefs.getString(ctx, "llm_key"), password = true) { Prefs.putString(ctx, "llm_key", it.trim()) } }

        item { SectionTitle("Make SPARK reliable") }
        item { SettingButton("Allow exact alarms") { if (Build.VERSION.SDK_INT >= 31) open(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(ctx))) } }
        item { SettingButton("Don't let battery saver stop SPARK") { openBatteryOptimisation(ctx) } }
        item { SettingButton("App settings (Autostart on Xiaomi, Oppo, Vivo…)") { open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx))) } }
        item { SettingButton("Set SPARK as digital assistant") { open(ctx, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } }
        item { Text("Torch tile: pull down quick settings, tap the edit (pencil) icon, and drag \"SPARK Torch\" in.", color = Muted, fontSize = 12.sp) }
        item { SettingButton("Turn on \"Hey Spark\" listening") { SparkListenerService.start(ctx) } }
        item { SettingButton("Turn off listening") { SparkListenerService.stop(ctx) } }
        item { SettingButton("Stop SOS") { SosManager.stop(ctx) } }
    }
}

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
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None
    )
}

@Composable
private fun SettingButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

private fun pkg(c: Context): Uri = Uri.parse("package:" + c.packageName)

private fun open(c: Context, i: Intent) {
    runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(c, "Not available on this phone", Toast.LENGTH_SHORT).show() }
}

@SuppressLint("BatteryLife")
private fun openBatteryOptimisation(c: Context) =
    open(c, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(c)))
