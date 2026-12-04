package com.anthony.huitheures.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.anthony.huitheures.data.SettingsStore

class AlertReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val posted = AlertReminderScheduler(context).onDue()
        if (pending != null) {
            val silent = context.getSystemService(AudioManager::class.java).ringerMode == AudioManager.RINGER_MODE_SILENT
            if (posted && silent && SettingsStore(context).load().vibrationEnabled)
                Handler(Looper.getMainLooper()).postDelayed({ pending.finish() }, WorkAlertVibrator.durationMs + 250L)
            else pending.finish()
        }
    }
}
