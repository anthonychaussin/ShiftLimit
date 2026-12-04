package com.anthony.huitheures.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.anthony.huitheures.MainActivity
import com.anthony.huitheures.R
import com.anthony.huitheures.model.TimerAction
import com.anthony.huitheures.model.TimerSettings
import com.anthony.huitheures.model.WorkState
import com.anthony.huitheures.model.WorkStatus

class WorkNotificationPublisher(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun showEvent(type: String, state: WorkState, settings: TimerSettings, reminder: Boolean = false): Boolean {
        if (!canNotify(settings)) return false
        val (title, body, id) = when (type) {
            WorkAlarmScheduler.TYPE_WARNING -> Triple("Objectif bientôt atteint", "Encore ${settings.warningMinutes} minutes de travail.", ID_WARNING)
            WorkAlarmScheduler.TYPE_GOAL -> Triple("Objectif atteint", "Tu as atteint ton objectif de travail.", ID_GOAL)
            WorkAlarmScheduler.TYPE_SHORT_END -> Triple("Pause courte terminée", "Le temps de travail a continué pendant la pause.", ID_SHORT)
            WorkAlarmScheduler.TYPE_LUNCH_MIN -> Triple("Pause minimale terminée", "Tu peux reprendre le travail.", ID_LUNCH_MIN)
            WorkAlarmScheduler.TYPE_LUNCH_REMINDER -> Triple("Il est temps de reprendre", "Ton rappel de pause déjeuner est atteint.", ID_LUNCH_REMINDER)
            else -> return false
        }
        val displayTitle = if (reminder) "Rappel : $title" else title
        val builder = base(displayTitle, body, settings, ongoing = false)
        val alertIntent = Intent(context, WorkAlertActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(WorkAlertActivity.EXTRA_TITLE, displayTitle)
            .putExtra(WorkAlertActivity.EXTRA_BODY, body)
            .putExtra(WorkAlertActivity.EXTRA_NOTIFICATION_ID, id)
        val alertPending = PendingIntent.getActivity(context, id, alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        builder.setContentIntent(alertPending).setFullScreenIntent(alertPending, true)
        val dismissIntent = Intent(context, AlertAcknowledgementReceiver::class.java)
            .putExtra(AlertAcknowledgementReceiver.EXTRA_NOTIFICATION_ID, id)
        val dismissPending = PendingIntent.getBroadcast(context, id, dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        builder.setDeleteIntent(dismissPending)
        if (type == WorkAlarmScheduler.TYPE_LUNCH_MIN || type == WorkAlarmScheduler.TYPE_LUNCH_REMINDER) {
            if (state.status == WorkStatus.LUNCH_BREAK && state.lunchMs(System.currentTimeMillis()) >= settings.lunchMinimumMs)
                builder.addAction(action("Reprendre le travail", TimerAction.RESUME_WORK))
        }
        if (type == WorkAlarmScheduler.TYPE_WARNING || type == WorkAlarmScheduler.TYPE_GOAL)
            builder.addAction(action("Terminer la journée", TimerAction.FINISH))
        manager.notify(id, builder.build())
        if (settings.vibrationEnabled) WorkAlertVibrator(context).vibrateIfSilent()
        if (!reminder) AlertReminderScheduler(context).start(type, id, settings)
        return true
    }

    fun syncOngoing(state: WorkState, settings: TimerSettings, nowMs: Long) {
        if (!canNotify(settings)) {
            manager.cancel(ID_ONGOING)
            return
        }
        val builder = when (state.status) {
            WorkStatus.SHORT_BREAK -> base("Pause courte en cours", "Reprends à tout moment.", settings, ongoing = true)
                .addAction(action("Reprendre le travail", TimerAction.RESUME_WORK))
            WorkStatus.LUNCH_BREAK -> base("Pause déjeuner en cours", "Le temps de travail est suspendu.", settings, ongoing = true)
                .addAction(action("Interruption de travail", TimerAction.INTERRUPT_LUNCH))
                .apply {
                    if (state.lunchMs(nowMs) >= settings.lunchMinimumMs)
                        addAction(action("Reprendre le travail", TimerAction.RESUME_WORK))
                }
            WorkStatus.LUNCH_INTERRUPTED -> base("Déjeuner interrompu", "Le temps de travail est compté.", settings, ongoing = true)
                .addAction(action("Reprendre la pause", TimerAction.RESUME_LUNCH))
            else -> null
        }
        if (builder == null) manager.cancel(ID_ONGOING)
        else manager.notify(ID_ONGOING, builder.build())
    }

    fun cancelAll() {
        AlertReminderScheduler(context).cancel()
        listOf(ID_ONGOING, ID_WARNING, ID_GOAL, ID_SHORT, ID_LUNCH_MIN, ID_LUNCH_REMINDER).forEach(manager::cancel)
    }

    private fun base(title: String, body: String, settings: TimerSettings, ongoing: Boolean): NotificationCompat.Builder {
        val channel = if (ongoing) CHANNEL_ONGOING else if (settings.vibrationEnabled) CHANNEL_ALERT else CHANNEL_SILENT
        ensureChannel(channel)
        val openApp = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openApp)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(if (ongoing) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (ongoing) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_ALARM)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
    }

    private fun action(label: String, action: TimerAction): NotificationCompat.Action {
        val intent = Intent(context, WorkActionReceiver::class.java).setAction(action.name)
        val pending = PendingIntent.getBroadcast(context, action.ordinal + 200, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Action.Builder(0, label, pending).build()
    }

    private fun ensureChannel(id: String) {
        val channel = NotificationChannel(
            id,
            when (id) {
                CHANNEL_ONGOING -> "Pauses en cours"
                CHANNEL_ALERT -> "Alertes ShiftLimit"
                else -> "Alertes sans vibration"
            },
            if (id == CHANNEL_ONGOING) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(id == CHANNEL_ALERT)
            if (id == CHANNEL_ALERT) vibrationPattern = WorkAlertVibrator.pattern
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    private fun canNotify(settings: TimerSettings): Boolean = settings.notificationsEnabled &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        manager.areNotificationsEnabled()

    companion object {
        const val ID_WARNING = 755
        const val ID_GOAL = 800
        const val ID_SHORT = 510
        const val ID_LUNCH_MIN = 530
        const val ID_LUNCH_REMINDER = 560
        const val ID_ONGOING = 500
        private const val CHANNEL_ALERT = "shiftlimit_alert_v3"
        private const val CHANNEL_SILENT = "shiftlimit_silent_v2"
        private const val CHANNEL_ONGOING = "shiftlimit_status_v2"
    }
}
