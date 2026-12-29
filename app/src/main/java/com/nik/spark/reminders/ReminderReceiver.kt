package com.nik.spark.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nik.spark.core.Prefs

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val code = i.getIntExtra("code", -1)
        when (i.action) {
            ACTION_FIRE -> {
                val r = ReminderScheduler.find(c, code) ?: return
                val msg = Messages.build(c, r.type, r.text)
                ReminderActions.announce(c, r.type, msg, code, r.text)
                ReminderScheduler.afterFire(c, r)
                if (r.type.nags) ReminderScheduler.nag(c, code, r.type, msg, 5)
            }
            ACTION_NAG -> {
                val type = runCatching { ReminderType.valueOf(i.getStringExtra("type") ?: "") }.getOrNull() ?: return
                val msg = i.getStringExtra("text") ?: ""
                ReminderActions.announce(c, type, "${Prefs.name(c)}, reminding you again. $msg", code, "", loud = true)
            }
            ACTION_DONE -> ReminderActions.done(c, code, i.getStringExtra("type"))
            ACTION_SNOOZE -> ReminderActions.snooze(c, code, i.getStringExtra("type"), i.getStringExtra("text") ?: "")
            ACTION_SKIP -> ReminderActions.dismiss(c, code)
        }
    }

    companion object {
        const val ACTION_FIRE = "com.nik.spark.FIRE"
        const val ACTION_NAG = "com.nik.spark.NAG"
        const val ACTION_DONE = "com.nik.spark.DONE"
        const val ACTION_SNOOZE = "com.nik.spark.SNOOZE"
        const val ACTION_SKIP = "com.nik.spark.SKIP"
    }
}
