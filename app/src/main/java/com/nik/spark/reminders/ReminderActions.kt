package com.nik.spark.reminders

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nik.spark.R
import com.nik.spark.SparkApp
import com.nik.spark.core.Prefs
import com.nik.spark.work.PunchManager

/** Speaking, notifying and handling Done / Snooze / Skip for reminders. */
object ReminderActions {

    fun announce(c: Context, type: ReminderType, msg: String, code: Int, rawText: String, loud: Boolean = false) {
        Prefs.putString(c, "last_rem_code", code.toString())
        Prefs.putString(c, "last_rem_type", type.name)
        Prefs.putString(c, "last_rem_text", rawText)
        if (Prefs.mode(c) != "SILENT") SpeakService.say(c, msg, Messages.style(c, type), loud)
        notify(c, type, msg, code, rawText)
    }

    fun lastCode(c: Context): Int = Prefs.getString(c, "last_rem_code", "-1").toIntOrNull() ?: -1
    fun lastType(c: Context): String = Prefs.getString(c, "last_rem_type")
    fun lastText(c: Context): String = Prefs.getString(c, "last_rem_text")

    private fun action(c: Context, act: String, code: Int, type: ReminderType, text: String, n: Int, label: String) =
        NotificationCompat.Action(0, label, PendingIntent.getBroadcast(c, code * 4 + n,
            Intent(c, ReminderReceiver::class.java).setAction(act)
                .putExtra("code", code).putExtra("type", type.name).putExtra("text", text),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))

    private fun notify(c: Context, type: ReminderType, msg: String, code: Int, rawText: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val n = NotificationCompat.Builder(c, SparkApp.CH_REMINDER)
            .setSmallIcon(R.drawable.ic_spark)
            .setContentTitle("SPARK · " + type.label)
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .addAction(action(c, ReminderReceiver.ACTION_DONE, code, type, rawText, 1, "Done"))
            .addAction(action(c, ReminderReceiver.ACTION_SNOOZE, code, type, rawText, 2, "Snooze 10 min"))
            .addAction(action(c, ReminderReceiver.ACTION_SKIP, code, type, rawText, 3, "Skip"))
            .build()
        NotificationManagerCompat.from(c).notify(code, n)
    }

    fun done(c: Context, code: Int, typeName: String?): String {
        dismiss(c, code)
        Prefs.putString(c, "last_rem_code", "-1")
        return when (typeName) {
            ReminderType.WATER.name -> {
                val n = Prefs.addGlass(c)
                "Nice! That's $n of ${Prefs.waterGoal(c)} glasses today."
            }
            ReminderType.PUNCH_IN.name -> PunchManager.punch(c, "IN")
            ReminderType.PUNCH_OUT.name -> PunchManager.punch(c, "OUT")
            else -> "Done, ${Prefs.name(c)}."
        }
    }

    fun snooze(c: Context, code: Int, typeName: String?, text: String): String {
        dismiss(c, code)
        val type = runCatching { ReminderType.valueOf(typeName ?: "") }.getOrDefault(ReminderType.CUSTOM)
        ReminderScheduler.once(c, type, System.currentTimeMillis() + 10 * 60_000L, text)
        return "Okay, I'll remind you again in 10 minutes."
    }

    fun dismiss(c: Context, code: Int) {
        ReminderScheduler.cancelNag(c, code)
        NotificationManagerCompat.from(c).cancel(code)
    }
}
