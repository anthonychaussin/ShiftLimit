package com.anthony.huitheures.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.anthony.huitheures.WorkTimerController
import com.anthony.huitheures.model.TimerAction

class WorkActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = runCatching { TimerAction.valueOf(intent.action ?: "") }.getOrNull() ?: return
        WorkTimerController(context).act(action)
    }
}
