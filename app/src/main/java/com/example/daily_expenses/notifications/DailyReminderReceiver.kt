package com.example.daily_expenses.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences("spendly_prefs", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(DailyReminderScheduler.PREF_ENABLED, false)
        if (!enabled) return

        val hour = prefs.getInt(DailyReminderScheduler.PREF_HOUR, DailyReminderScheduler.DEFAULT_HOUR)
        val minute = prefs.getInt(DailyReminderScheduler.PREF_MINUTE, DailyReminderScheduler.DEFAULT_MINUTE)

        DailyReminderScheduler.showReminderNotification(context)
        // Schedule the next day's reminder
        DailyReminderScheduler.schedule(context, hour, minute)
    }
}

class BootReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences("spendly_prefs", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(DailyReminderScheduler.PREF_ENABLED, false)
        if (!enabled) return

        val hour = prefs.getInt(DailyReminderScheduler.PREF_HOUR, DailyReminderScheduler.DEFAULT_HOUR)
        val minute = prefs.getInt(DailyReminderScheduler.PREF_MINUTE, DailyReminderScheduler.DEFAULT_MINUTE)
        DailyReminderScheduler.schedule(context, hour, minute)
    }
}
