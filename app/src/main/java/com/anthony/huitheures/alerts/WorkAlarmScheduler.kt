package com.anthony.huitheures.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.anthony.huitheures.model.TimerSettings
import com.anthony.huitheures.model.WorkState
import com.anthony.huitheures.model.WorkStatus
import com.anthony.huitheures.model.nextLocalMidnightMs

class WorkAlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun schedule(state: WorkState, settings: TimerSettings, nowMs: Long = System.currentTimeMillis()) {
        cancel()
        if (state.status == WorkStatus.NOT_STARTED) return
        scheduleAt(nextLocalMidnightMs(nowMs), resetIntent())

        when (state.status) {
            WorkStatus.RUNNING, WorkStatus.SHORT_BREAK, WorkStatus.LUNCH_INTERRUPTED -> {
                val worked = state.workedMs(nowMs)
                val warningAt = (settings.goalMs - settings.warningMs).coerceAtLeast(0L)
                if (settings.notificationsEnabled && settings.warningMinutes > 0 && worked < warningAt)
                    scheduleAt(nowMs + warningAt - worked, alertIntent(TYPE_WARNING))
                if (settings.notificationsEnabled && worked < settings.goalMs)
                    scheduleAt(nowMs + settings.goalMs - worked, alertIntent(TYPE_GOAL))
                if (state.status == WorkStatus.SHORT_BREAK)
                    scheduleAt(nowMs + state.remainingShortBreakMs(nowMs), alertIntent(TYPE_SHORT_END))
            }
            WorkStatus.LUNCH_BREAK -> {
                val lunch = state.lunchMs(nowMs)
                if (settings.notificationsEnabled && lunch < settings.lunchMinimumMs)
                    scheduleAt(nowMs + settings.lunchMinimumMs - lunch, alertIntent(TYPE_LUNCH_MIN))
                if (settings.notificationsEnabled && lunch < settings.lunchReminderMs)
                    scheduleAt(nowMs + settings.lunchReminderMs - lunch, alertIntent(TYPE_LUNCH_REMINDER))
            }
            WorkStatus.NOT_STARTED -> Unit
        }
    }

    fun cancel() {
        TYPES.forEach { alarmManager.cancel(alertIntent(it)) }
        alarmManager.cancel(resetIntent())
    }

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun scheduleAt(atMs: Long, intent: PendingIntent) {
        if (canScheduleExact()) alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, intent)
        else alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, intent)
    }

    private fun alertIntent(type: String): PendingIntent = PendingIntent.getBroadcast(
        context, TYPES.indexOf(type) + 1,
        Intent(context, WorkAlertReceiver::class.java).setAction(type),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun resetIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, 100,
        Intent(context, DayResetReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        const val TYPE_WARNING = "com.anthony.huitheures.WARNING"
        const val TYPE_GOAL = "com.anthony.huitheures.GOAL"
        const val TYPE_SHORT_END = "com.anthony.huitheures.SHORT_END"
        const val TYPE_LUNCH_MIN = "com.anthony.huitheures.LUNCH_MIN"
        const val TYPE_LUNCH_REMINDER = "com.anthony.huitheures.LUNCH_REMINDER"
        private val TYPES = listOf(TYPE_WARNING, TYPE_GOAL, TYPE_SHORT_END, TYPE_LUNCH_MIN, TYPE_LUNCH_REMINDER)
    }
}
