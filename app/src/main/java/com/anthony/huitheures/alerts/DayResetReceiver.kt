package com.anthony.huitheures.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.anthony.huitheures.WorkTimerController

class DayResetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WorkTimerController(context).refresh()
    }
}
