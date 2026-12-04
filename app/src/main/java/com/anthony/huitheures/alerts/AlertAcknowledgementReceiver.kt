package com.anthony.huitheures.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlertAcknowledgementReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlertReminderScheduler(context).cancelIf(intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1))
    }

    companion object { const val EXTRA_NOTIFICATION_ID = "notification_id" }
}
