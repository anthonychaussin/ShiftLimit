package com.anthony.huitheures.alerts

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.anthony.huitheures.WorkTimerController
import com.anthony.huitheures.data.WorkStateStore
import com.anthony.huitheures.model.TimerSettings
import com.anthony.huitheures.model.WorkStatus
import com.anthony.huitheures.model.localEpochDay

/** Keeps one reminder for the latest unacknowledged alert. */
class AlertReminderScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("alert_reminder", Context.MODE_PRIVATE)

    fun start(type: String, notificationId: Int, settings: TimerSettings, nowMs: Long = System.currentTimeMillis()) {
        cancel()
        if (!settings.notificationsEnabled || settings.maxReminderCount == 0) return
        val nextAt = nowMs + INTERVAL_MS
        prefs.edit().putString(KEY_TYPE, type).putInt(KEY_ID, notificationId)
            .putInt(KEY_COUNT, 0).putLong(KEY_NEXT_AT, nextAt)
            .putLong(KEY_DAY, localEpochDay(nowMs)).commit()
        scheduleAt(nextAt)
    }

    fun onDue(nowMs: Long = System.currentTimeMillis()): Boolean {
        val type = prefs.getString(KEY_TYPE, null) ?: return false
        val notificationId = prefs.getInt(KEY_ID, -1)
        val nextAt = prefs.getLong(KEY_NEXT_AT, Long.MAX_VALUE)
        val count = prefs.getInt(KEY_COUNT, 0)
        val controller = WorkTimerController(context)
        val state = controller.current(nowMs)
        val settings = controller.settings()
        if (prefs.getString(KEY_TYPE, null) != type || prefs.getLong(KEY_NEXT_AT, -1) != nextAt)
            return false // A newer alert replaced this reminder while the state was refreshed.
        if (prefs.getLong(KEY_DAY, -1) != localEpochDay(nowMs) ||
            state.status == WorkStatus.NOT_STARTED || !settings.notificationsEnabled ||
            count >= settings.maxReminderCount
        ) {
            cancel()
            return false
        }
        if (nowMs + 1_000L < nextAt) return false
        // Repost as a new alert so Android and the connected bracelet alert again.
        context.getSystemService(NotificationManager::class.java).cancel(notificationId)
        if (!WorkNotificationPublisher(context).showEvent(type, state, settings, reminder = true)) {
            cancel()
            return false
        }
        val newCount = count + 1
        if (newCount >= settings.maxReminderCount) cancel()
        else {
            val followingAt = nowMs + INTERVAL_MS
            prefs.edit().putInt(KEY_COUNT, newCount).putLong(KEY_NEXT_AT, followingAt).commit()
            scheduleAt(followingAt)
        }
        return true
    }

    fun resume(nowMs: Long = System.currentTimeMillis()) {
        if (prefs.getString(KEY_TYPE, null) == null) return
        val settings = WorkTimerController(context).settings()
        if (!settings.notificationsEnabled || settings.maxReminderCount <= prefs.getInt(KEY_COUNT, 0) ||
            prefs.getLong(KEY_DAY, -1) != localEpochDay(nowMs) ||
            WorkStateStore(context).load(nowMs).status == WorkStatus.NOT_STARTED) {
            cancel()
            return
        }
        scheduleAt(prefs.getLong(KEY_NEXT_AT, nowMs).coerceAtLeast(nowMs + 1_000L))
    }

    fun cancelIf(notificationId: Int) {
        if (prefs.getInt(KEY_ID, -1) == notificationId) cancel()
    }

    fun cancel() {
        alarms.cancel(pendingIntent())
        prefs.edit().clear().commit()
    }

    private fun scheduleAt(atMs: Long) {
        val pending = pendingIntent()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms())
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pending)
    }

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(context, 120,
        Intent(context, AlertReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    companion object {
        const val INTERVAL_MS = 2 * 60_000L
        private const val KEY_TYPE = "type"
        private const val KEY_ID = "notification_id"
        private const val KEY_COUNT = "count"
        private const val KEY_NEXT_AT = "next_at"
        private const val KEY_DAY = "day_epoch"
    }
}
