package com.anthony.huitheures.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.anthony.huitheures.WorkTimerController
import com.anthony.huitheures.data.WorkStateStore
import com.anthony.huitheures.model.WorkStatus

class WorkAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.action ?: return
        val pendingResult = goAsync()
        val controller = WorkTimerController(context)
        val store = WorkStateStore(context)
        val nowMs = System.currentTimeMillis()
        val state = controller.current(nowMs)
        val settings = controller.settings()
        val eligible = when (type) {
            WorkAlarmScheduler.TYPE_WARNING -> state.status in WORKING &&
                state.workedMs(nowMs) >= (settings.goalMs - settings.warningMs).coerceAtLeast(0L) &&
                state.workedMs(nowMs) < settings.goalMs
            WorkAlarmScheduler.TYPE_GOAL -> state.status in WORKING && state.workedMs(nowMs) >= settings.goalMs
            WorkAlarmScheduler.TYPE_SHORT_END -> false // current() normalizes and posts this alert once.
            WorkAlarmScheduler.TYPE_LUNCH_MIN -> state.status == WorkStatus.LUNCH_BREAK && state.lunchMs(nowMs) >= settings.lunchMinimumMs
            WorkAlarmScheduler.TYPE_LUNCH_REMINDER -> state.status == WorkStatus.LUNCH_BREAK && state.lunchMs(nowMs) >= settings.lunchReminderMs
            else -> false
        }
        if (eligible && !store.wasDelivered(type)) {
            val posted = WorkNotificationPublisher(context).showEvent(type, state, settings)
            if (posted) store.markDelivered(type)
            if (type == WorkAlarmScheduler.TYPE_LUNCH_MIN)
                WorkNotificationPublisher(context).syncOngoing(state, settings, nowMs)
        }
        // A background receiver can be stopped as soon as it returns. Keep it alive
        // until the app's vibration pattern has finished in silent mode.
        if (pendingResult != null) {
            val silent = context.getSystemService(AudioManager::class.java).ringerMode == AudioManager.RINGER_MODE_SILENT
            if (settings.notificationsEnabled && settings.vibrationEnabled && silent)
                Handler(Looper.getMainLooper()).postDelayed({ pendingResult.finish() }, WorkAlertVibrator.durationMs + 250L)
            else pendingResult.finish()
        }
    }

    fun catchUp(context: Context) {
        val controller = WorkTimerController(context)
        val state = controller.current()
        val settings = controller.settings()
        val nowMs = System.currentTimeMillis()
        val due = when (state.status) {
            WorkStatus.RUNNING, WorkStatus.SHORT_BREAK, WorkStatus.LUNCH_INTERRUPTED -> {
                val worked = state.workedMs(nowMs)
                when {
                    worked >= settings.goalMs -> listOf(WorkAlarmScheduler.TYPE_GOAL)
                    settings.warningMinutes > 0 && worked >= settings.goalMs - settings.warningMs ->
                        listOf(WorkAlarmScheduler.TYPE_WARNING)
                    else -> emptyList()
                }
            }
            WorkStatus.LUNCH_BREAK -> buildList {
                if (state.lunchMs(nowMs) >= settings.lunchMinimumMs) add(WorkAlarmScheduler.TYPE_LUNCH_MIN)
                if (state.lunchMs(nowMs) >= settings.lunchReminderMs) add(WorkAlarmScheduler.TYPE_LUNCH_REMINDER)
            }
            WorkStatus.NOT_STARTED -> emptyList()
        }
        due.forEach { onReceive(context, Intent(context, WorkAlertReceiver::class.java).setAction(it)) }
    }

    private companion object {
        val WORKING = setOf(WorkStatus.RUNNING, WorkStatus.SHORT_BREAK, WorkStatus.LUNCH_INTERRUPTED)
    }
}
