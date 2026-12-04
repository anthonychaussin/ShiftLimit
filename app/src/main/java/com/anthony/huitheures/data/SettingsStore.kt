package com.anthony.huitheures.data

import android.content.Context
import com.anthony.huitheures.model.TimerSettings

class SettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("shiftlimit_settings", Context.MODE_PRIVATE)

    fun load(): TimerSettings = TimerSettings(
        goalMinutes = preferences.getInt("goal_minutes", 480),
        warningMinutes = preferences.getInt("warning_minutes", 5),
        lunchMinimumMinutes = preferences.getInt("lunch_minimum_minutes", 30),
        lunchReminderMinutes = preferences.getInt("lunch_reminder_minutes", 60),
        notificationsEnabled = preferences.getBoolean("notifications_enabled", true),
        vibrationEnabled = preferences.getBoolean("vibration_enabled", true),
        maxReminderCount = preferences.getInt("max_reminder_count", 1)
    ).validated()

    fun save(settings: TimerSettings) {
        val safe = settings.validated()
        preferences.edit()
            .putInt("goal_minutes", safe.goalMinutes)
            .putInt("warning_minutes", safe.warningMinutes)
            .putInt("lunch_minimum_minutes", safe.lunchMinimumMinutes)
            .putInt("lunch_reminder_minutes", safe.lunchReminderMinutes)
            .putBoolean("notifications_enabled", safe.notificationsEnabled)
            .putBoolean("vibration_enabled", safe.vibrationEnabled)
            .putInt("max_reminder_count", safe.maxReminderCount)
            .commit()
    }
}
