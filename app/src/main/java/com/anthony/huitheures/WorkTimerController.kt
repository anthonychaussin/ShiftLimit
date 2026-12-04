package com.anthony.huitheures

import android.content.Context
import com.anthony.huitheures.alerts.WorkAlarmScheduler
import com.anthony.huitheures.alerts.AlertReminderScheduler
import com.anthony.huitheures.alerts.WorkNotificationPublisher
import com.anthony.huitheures.data.SettingsStore
import com.anthony.huitheures.data.WorkStateStore
import com.anthony.huitheures.model.TimerAction
import com.anthony.huitheures.model.TimerSettings
import com.anthony.huitheures.model.WorkState
import com.anthony.huitheures.model.WorkStatus
import com.anthony.huitheures.model.transition

class WorkTimerController(context: Context) {
    private val appContext = context.applicationContext
    private val store = WorkStateStore(appContext)
    private val settingsStore = SettingsStore(appContext)
    private val scheduler = WorkAlarmScheduler(appContext)
    private val notifications = WorkNotificationPublisher(appContext)

    fun settings(): TimerSettings = settingsStore.load()

    fun current(nowMs: Long = System.currentTimeMillis()): WorkState = synchronized(lock) {
        val previousDay = store.isFromPreviousDay(nowMs)
        val state = store.load(nowMs)
        if (previousDay) {
            scheduler.cancel()
            notifications.cancelAll()
        }
        val normalized = state.normalize(nowMs)
        if (normalized != state) {
            store.save(normalized, nowMs)
            scheduler.schedule(normalized, settings(), nowMs)
            notifications.syncOngoing(normalized, settings(), nowMs)
            if (state.status == WorkStatus.SHORT_BREAK)
                notifications.showEvent(WorkAlarmScheduler.TYPE_SHORT_END, normalized, settings())
        }
        normalized
    }

    fun refresh(nowMs: Long = System.currentTimeMillis()): WorkState = synchronized(lock) {
        val state = current(nowMs)
        scheduler.schedule(state, settings(), nowMs)
        notifications.syncOngoing(state, settings(), nowMs)
        state
    }

    fun act(action: TimerAction, nowMs: Long = System.currentTimeMillis(), shortMinutes: Int = 0): WorkState = synchronized(lock) {
        val old = current(nowMs)
        val next = old.transition(action, nowMs, settings(), shortMinutes)
        if (next != old) {
            AlertReminderScheduler(appContext).cancel()
            if (next.status == WorkStatus.NOT_STARTED) store.clear() else store.save(next, nowMs)
            scheduler.schedule(next, settings(), nowMs)
            notifications.syncOngoing(next, settings(), nowMs)
            if (next.status == WorkStatus.NOT_STARTED) notifications.cancelAll()
        }
        next
    }

    fun saveSettings(value: TimerSettings, nowMs: Long = System.currentTimeMillis()) = synchronized(lock) {
        val oldSettings = settings()
        settingsStore.save(value)
        val state = current(nowMs)
        if (oldSettings.goalMinutes != settings().goalMinutes || oldSettings.warningMinutes != settings().warningMinutes) {
            store.clearDeliveryFlag(WorkAlarmScheduler.TYPE_WARNING)
            store.clearDeliveryFlag(WorkAlarmScheduler.TYPE_GOAL)
        }
        if (oldSettings.lunchMinimumMinutes != settings().lunchMinimumMinutes)
            store.clearDeliveryFlag(WorkAlarmScheduler.TYPE_LUNCH_MIN)
        if (oldSettings.lunchReminderMinutes != settings().lunchReminderMinutes)
            store.clearDeliveryFlag(WorkAlarmScheduler.TYPE_LUNCH_REMINDER)
        scheduler.schedule(state, settings(), nowMs)
        if (!settings().notificationsEnabled) notifications.cancelAll()
        else if (settings().maxReminderCount == 0) AlertReminderScheduler(appContext).cancel()
        notifications.syncOngoing(state, settings(), nowMs)
    }

    companion object { private val lock = Any() }
}
