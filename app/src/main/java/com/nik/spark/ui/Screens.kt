package com.nik.spark.ui

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nik.spark.core.Prefs
import com.nik.spark.reminders.ReminderScheduler
import com.nik.spark.reminders.ReminderType
import com.nik.spark.voice.Speaker
import com.nik.spark.voice.VoiceStyle
import com.nik.spark.work.PunchManager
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

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Eyebrow("HEALTH & ROUTINE")
            Hero("Spoken ", "reminders")
            Text("Tip: you can also just say \"Hey Spark, remind me to drink water every hour till 6\".", color = Muted, fontSize = 12.sp)
        }
        item {
            SparkCard {
                Text("💧 Drink water", fontWeight = FontWeight.Bold)
                Text("Every $waterEvery minutes, 9 AM – 9 PM", color = Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(45, 60, 90).forEach { m ->
                        FilterChip(selected = waterEvery == m, onClick = { waterEvery = m }, label = { Text("$m min") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF14334B), selectedLabelColor = SparkCyan))
                    }
                }
                GradientButton("Start water reminders") {
                    ReminderScheduler.series(ctx, ReminderType.WATER, waterEvery, 9, 21); refresh++; toast("Water reminders on")
                }
            }
        }
        item { TimeCard("🕘 Punch in", "\"Hey Nik, make punch in.\"") { pick("Punch in") { h, m -> ReminderScheduler.daily(ctx, ReminderType.PUNCH_IN, h, m) } } }
        item { TimeCard("🏁 Punch out", "\"Hey Nik, shift is over. Make punch out.\"") { pick("Punch out") { h, m -> ReminderScheduler.daily(ctx, ReminderType.PUNCH_OUT, h, m) } } }
        item { TimeCard("⏰ Wake-up alarm", "Speaks the time, louder if you don't respond") { pick("Alarm") { h, m -> ReminderScheduler.daily(ctx, ReminderType.WAKE_UP, h, m) } } }
        item { TimeCard("💊 Medicine", "Daily, in a soft caring voice") { pick("Medicine") { h, m -> ReminderScheduler.daily(ctx, ReminderType.MEDICINE, h, m) } } }
        item { TimeCard("🍛 Lunch", "Meal reminder") { pick("Lunch") { h, m -> ReminderScheduler.daily(ctx, ReminderType.MEAL, h, m, "lunch") } } }
        item { TimeCard("☀️ Daily briefing", "Date, battery, water goal, usual punch time") { pick("Briefing") { h, m -> ReminderScheduler.daily(ctx, ReminderType.BRIEFING, h, m) } } }
        item {
            SparkCard {
                Text("👀 Eye and stretch breaks", fontWeight = FontWeight.Bold)
                Text("Eye break every 20 min, stretch every 50 min, 9 AM – 6 PM", color = Muted, fontSize = 13.sp)
                GradientButton("Start break reminders") {
                    ReminderScheduler.series(ctx, ReminderType.EYE_BREAK, 20, 9, 18)
                    ReminderScheduler.series(ctx, ReminderType.POSTURE, 50, 9, 18)
                    refresh++; toast("Break reminders on")
                }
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
        item { Spacer(Modifier.height(12.dp)) }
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
            GradientButton("Set time", onClick = onSet)
        }
    }
}

// ---------------------------------------------------------------- Punch

@Composable
fun PunchScreen() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val status = remember(tick) { PunchManager.status(ctx) }
    val log = remember(tick) { PunchManager.all(ctx).reversed().take(40) }
    val habit = remember(tick) { Prefs.getString(ctx, "habit_note") }

    fun punch(dir: String) {
        val msg = PunchManager.punch(ctx, dir)
        SparkBus.add(false, msg)
        Speaker.speak(ctx, msg, Prefs.replyVoice(ctx), VoiceStyle.SMOOTH_AI)
        tick++
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Eyebrow("WORK")
            Hero("Punch ", "log")
        }
        item {
            SparkCard {
                Text(status)
                if (habit.isNotBlank()) Text(habit, color = SparkCyan, fontSize = 13.sp)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientButton("Punch in", Modifier.weight(1f)) { punch("IN") }
                GradientButton("Punch out", Modifier.weight(1f)) { punch("OUT") }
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
        item { Spacer(Modifier.height(12.dp)) }
    }
}
