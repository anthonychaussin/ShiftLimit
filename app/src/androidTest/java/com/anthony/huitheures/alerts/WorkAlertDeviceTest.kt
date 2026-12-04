package com.anthony.huitheures.alerts

import android.app.NotificationManager
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anthony.huitheures.data.SettingsStore
import com.anthony.huitheures.data.WorkStateStore
import com.anthony.huitheures.model.MINUTE_MS
import com.anthony.huitheures.model.WorkState
import com.anthony.huitheures.model.WorkStatus
import com.anthony.huitheures.model.localEpochDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkAlertDeviceTest {
    @Test fun legacyPausedDayMigratesToLunch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = WorkStateStore(context)
        val original = store.load()
        val now = System.currentTimeMillis()
        try {
            store.clear()
            context.getSharedPreferences("work_timer", Context.MODE_PRIVATE).edit()
                .putString("status", "PAUSED")
                .putLong("accumulated_ms", 2 * 60 * MINUTE_MS)
                .putLong("paused_ms", 15 * MINUTE_MS)
                .putLong("pause_started_at_ms", now - 5 * MINUTE_MS)
                .putLong("day_epoch", localEpochDay(now))
                .commit()
            val migrated = store.load(now)
            assertEquals(WorkStatus.LUNCH_BREAK, migrated.status)
            assertEquals(20 * MINUTE_MS, migrated.lunchMs(now))
            assertEquals(2 * 60 * MINUTE_MS, migrated.workedMs(now))
        } finally {
            store.clear()
            if (original.status != WorkStatus.NOT_STARTED) store.save(original)
        }
    }

    @Test fun goalNotificationActionFinishesDay() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = WorkStateStore(context)
        val settingsStore = SettingsStore(context)
        val scheduler = WorkAlarmScheduler(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val originalState = store.load()
        val originalSettings = settingsStore.load()
        assumeTrue(manager.areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        try {
            store.clear()
            settingsStore.save(originalSettings.copy(goalMinutes = 1, notificationsEnabled = true))
            store.save(WorkState(WorkStatus.RUNNING, accumulatedMs = MINUTE_MS,
                sessionStartedAtMs = System.currentTimeMillis()))
            WorkAlertReceiver().onReceive(context, Intent(context, WorkAlertReceiver::class.java)
                .setAction(WorkAlarmScheduler.TYPE_GOAL))
            val postedDeadline = System.currentTimeMillis() + 5_000L
            while (System.currentTimeMillis() < postedDeadline &&
                manager.activeNotifications.none { it.id == WorkNotificationPublisher.ID_GOAL })
                Thread.sleep(100L)
            val notification = manager.activeNotifications.first { it.id == WorkNotificationPublisher.ID_GOAL }.notification
            val finish = notification.actions.first { it.title.toString() == "Terminer la journée" }
            finish.actionIntent.send()
            val deadline = System.currentTimeMillis() + 5_000L
            while (System.currentTimeMillis() < deadline && store.load().status != WorkStatus.NOT_STARTED)
                Thread.sleep(100L)
            assertEquals(WorkStatus.NOT_STARTED, store.load().status)
        } finally {
            AlertReminderScheduler(context).cancel()
            store.clear()
            if (originalState.status != WorkStatus.NOT_STARTED) store.save(originalState)
            settingsStore.save(originalSettings)
            scheduler.schedule(originalState, originalSettings)
            manager.cancel(WorkNotificationPublisher.ID_GOAL)
        }
    }

    @Test fun shortBreakEndsFromAlarmWhileAppIsClosed() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = WorkStateStore(context)
        val settingsStore = SettingsStore(context)
        val scheduler = WorkAlarmScheduler(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val originalState = store.load()
        val originalSettings = settingsStore.load()
        assumeTrue(manager.areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        assumeTrue(scheduler.canScheduleExact())
        try {
            store.clear()
            val now = System.currentTimeMillis()
            val state = WorkState(WorkStatus.SHORT_BREAK, sessionStartedAtMs = now,
                shortBreakStartedAtMs = now, shortBreakDurationMs = 3_000L)
            store.save(state)
            settingsStore.save(originalSettings.copy(notificationsEnabled = true))
            scheduler.schedule(state, settingsStore.load(), now)
            val deadline = now + 15_000L
            while (System.currentTimeMillis() < deadline &&
                (store.load().status != WorkStatus.RUNNING ||
                    manager.activeNotifications.none { it.id == WorkNotificationPublisher.ID_SHORT }))
                Thread.sleep(250L)
            assertEquals(WorkStatus.RUNNING, store.load().status)
            assertTrue(manager.activeNotifications.any { it.id == WorkNotificationPublisher.ID_SHORT })
        } finally {
            AlertReminderScheduler(context).cancel()
            store.clear()
            if (originalState.status != WorkStatus.NOT_STARTED) store.save(originalState)
            settingsStore.save(originalSettings)
            scheduler.schedule(originalState, originalSettings)
            manager.cancel(WorkNotificationPublisher.ID_SHORT)
        }
    }

    @Test fun reminderRepeatsOnlyUntilAcknowledged() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = WorkStateStore(context)
        val settingsStore = SettingsStore(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val originalState = store.load()
        val originalSettings = settingsStore.load()
        assumeTrue(manager.areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        val now = System.currentTimeMillis()
        try {
            store.clear()
            store.save(WorkState(WorkStatus.RUNNING, sessionStartedAtMs = now))
            settingsStore.save(originalSettings.copy(maxReminderCount = 2, notificationsEnabled = true))
            val reminders = AlertReminderScheduler(context)
            reminders.start(WorkAlarmScheduler.TYPE_SHORT_END, WorkNotificationPublisher.ID_SHORT,
                settingsStore.load(), now)
            assertTrue(reminders.onDue(now + AlertReminderScheduler.INTERVAL_MS))
            val posted = manager.activeNotifications.first { it.id == WorkNotificationPublisher.ID_SHORT }
            assertEquals("Rappel : Pause courte terminée", posted.notification.extras.getString(Notification.EXTRA_TITLE))
            assertTrue(reminders.onDue(now + 2 * AlertReminderScheduler.INTERVAL_MS))
            assertFalse(reminders.onDue(now + 3 * AlertReminderScheduler.INTERVAL_MS))
            reminders.start(WorkAlarmScheduler.TYPE_SHORT_END, WorkNotificationPublisher.ID_SHORT,
                settingsStore.load(), now)
            AlertAcknowledgementReceiver().onReceive(context,
                Intent(context, AlertAcknowledgementReceiver::class.java)
                    .putExtra(AlertAcknowledgementReceiver.EXTRA_NOTIFICATION_ID, WorkNotificationPublisher.ID_SHORT))
            assertFalse(reminders.onDue(now + AlertReminderScheduler.INTERVAL_MS))
        } finally {
            AlertReminderScheduler(context).cancel()
            manager.cancel(WorkNotificationPublisher.ID_SHORT)
            store.clear()
            if (originalState.status != WorkStatus.NOT_STARTED) store.save(originalState)
            settingsStore.save(originalSettings)
            WorkAlarmScheduler(context).schedule(originalState, originalSettings)
        }
    }
}
