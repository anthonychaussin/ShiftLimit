package com.anthony.huitheures.data

import android.content.Context
import com.anthony.huitheures.model.WorkState
import com.anthony.huitheures.model.WorkStatus
import com.anthony.huitheures.model.localEpochDay

class WorkStateStore(context: Context) {
    private val preferences = context.getSharedPreferences("work_timer", Context.MODE_PRIVATE)

    fun load(nowMs: Long = System.currentTimeMillis()): WorkState {
        val day = preferences.getLong(KEY_DAY, localEpochDay(nowMs))
        if (day != localEpochDay(nowMs)) {
            clear()
            return WorkState()
        }
        val oldStatus = preferences.getString(KEY_STATUS, WorkStatus.NOT_STARTED.name)
        val status = if (oldStatus == "PAUSED") WorkStatus.LUNCH_BREAK else
            runCatching { WorkStatus.valueOf(oldStatus!!) }.getOrDefault(WorkStatus.NOT_STARTED)
        val state = WorkState(
            status = status,
            accumulatedMs = preferences.getLong(KEY_ACCUMULATED, 0L).coerceAtLeast(0L),
            sessionStartedAtMs = longOrNull(KEY_STARTED_AT),
            lunchAccumulatedMs = preferences.getLong(KEY_LUNCH_ACCUMULATED,
                preferences.getLong("paused_ms", 0L)).coerceAtLeast(0L),
            lunchStartedAtMs = longOrNull(KEY_LUNCH_STARTED) ?: longOrNull("pause_started_at_ms"),
            lunchFinished = preferences.getBoolean(KEY_LUNCH_FINISHED,
                oldStatus == "RUNNING" && preferences.getLong("paused_ms", 0L) > 0L),
            shortBreakStartedAtMs = longOrNull(KEY_SHORT_STARTED),
            shortBreakDurationMs = preferences.getLong(KEY_SHORT_DURATION, 0L)
        )
        return if (status == WorkStatus.NOT_STARTED ||
            (status in listOf(WorkStatus.RUNNING, WorkStatus.SHORT_BREAK, WorkStatus.LUNCH_INTERRUPTED) && state.sessionStartedAtMs == null) ||
            (status == WorkStatus.LUNCH_BREAK && state.lunchStartedAtMs == null)) {
            WorkState()
        } else state
    }

    fun save(state: WorkState, nowMs: Long = System.currentTimeMillis()) {
        preferences.edit()
            .putString(KEY_STATUS, state.status.name)
            .putLong(KEY_ACCUMULATED, state.accumulatedMs)
            .putLong(KEY_STARTED_AT, state.sessionStartedAtMs ?: NO_START)
            .putLong(KEY_LUNCH_ACCUMULATED, state.lunchAccumulatedMs)
            .putLong(KEY_LUNCH_STARTED, state.lunchStartedAtMs ?: NO_START)
            .putBoolean(KEY_LUNCH_FINISHED, state.lunchFinished)
            .putLong(KEY_SHORT_STARTED, state.shortBreakStartedAtMs ?: NO_START)
            .putLong(KEY_SHORT_DURATION, state.shortBreakDurationMs)
            .putLong(KEY_DAY, localEpochDay(nowMs))
            .remove("paused_ms")
            .remove("pause_started_at_ms")
            .commit()
    }

    fun isFromPreviousDay(nowMs: Long = System.currentTimeMillis()): Boolean =
        preferences.contains(KEY_DAY) && preferences.getLong(KEY_DAY, 0L) != localEpochDay(nowMs)

    fun clear() { preferences.edit().clear().commit() }

    fun wasDelivered(type: String): Boolean = preferences.getBoolean("delivered_$type", false)

    fun markDelivered(type: String) { preferences.edit().putBoolean("delivered_$type", true).commit() }

    fun clearDeliveryFlag(type: String) { preferences.edit().remove("delivered_$type").commit() }

    private fun longOrNull(key: String): Long? = preferences.getLong(key, NO_START)
        .takeUnless { it == NO_START }

    private companion object {
        const val KEY_STATUS = "status"
        const val KEY_ACCUMULATED = "accumulated_ms"
        const val KEY_STARTED_AT = "session_started_at_ms"
        const val KEY_LUNCH_ACCUMULATED = "lunch_accumulated_ms"
        const val KEY_LUNCH_STARTED = "lunch_started_at_ms"
        const val KEY_LUNCH_FINISHED = "lunch_finished"
        const val KEY_SHORT_STARTED = "short_break_started_at_ms"
        const val KEY_SHORT_DURATION = "short_break_duration_ms"
        const val KEY_DAY = "day_epoch"
        const val NO_START = -1L
    }
}
