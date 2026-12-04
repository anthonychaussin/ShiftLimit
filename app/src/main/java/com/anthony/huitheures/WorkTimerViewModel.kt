package com.anthony.huitheures

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.anthony.huitheures.alerts.WorkAlertReceiver
import com.anthony.huitheures.model.TimerAction
import com.anthony.huitheures.model.TimerSettings
import com.anthony.huitheures.model.WorkState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class WorkTimerViewModel(application: Application) : AndroidViewModel(application) {
    private val controller = WorkTimerController(application)
    private val mutableState = MutableStateFlow(controller.refresh())
    private val mutableSettings = MutableStateFlow(controller.settings())
    val state: StateFlow<WorkState> = mutableState.asStateFlow()
    val settings: StateFlow<TimerSettings> = mutableSettings.asStateFlow()

    fun refresh() {
        mutableState.value = controller.current()
        mutableSettings.value = controller.settings()
    }

    fun act(action: TimerAction, shortMinutes: Int = 0) {
        mutableState.value = controller.act(action, shortMinutes = shortMinutes)
    }

    fun saveSettings(settings: TimerSettings) {
        controller.saveSettings(settings)
        WorkAlertReceiver().catchUp(getApplication())
        mutableSettings.value = controller.settings()
        mutableState.value = controller.current()
    }
}
