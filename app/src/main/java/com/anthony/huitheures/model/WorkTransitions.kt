package com.anthony.huitheures.model

enum class TimerAction { START, SHORT_BREAK, LUNCH_BREAK, RESUME_WORK, INTERRUPT_LUNCH, RESUME_LUNCH, FINISH }

fun WorkState.transition(
    action: TimerAction,
    nowMs: Long,
    settings: TimerSettings,
    shortBreakMinutes: Int = 0
): WorkState {
    val current = normalize(nowMs)
    return when (action) {
        TimerAction.START -> if (current.status == WorkStatus.NOT_STARTED)
            WorkState(status = WorkStatus.RUNNING, sessionStartedAtMs = nowMs) else current
        TimerAction.SHORT_BREAK -> if (current.status == WorkStatus.RUNNING && shortBreakMinutes in listOf(5, 10, 15, 20))
            current.copy(status = WorkStatus.SHORT_BREAK, shortBreakStartedAtMs = nowMs,
                shortBreakDurationMs = shortBreakMinutes * MINUTE_MS) else current
        TimerAction.LUNCH_BREAK -> if (current.status == WorkStatus.RUNNING && !current.lunchFinished)
            current.copy(status = WorkStatus.LUNCH_BREAK, accumulatedMs = current.workedMs(nowMs),
                sessionStartedAtMs = null, lunchStartedAtMs = nowMs) else current
        TimerAction.RESUME_WORK -> when (current.status) {
            WorkStatus.SHORT_BREAK -> current.copy(status = WorkStatus.RUNNING,
                shortBreakStartedAtMs = null, shortBreakDurationMs = 0L)
            WorkStatus.LUNCH_BREAK -> if (current.lunchMs(nowMs) >= settings.lunchMinimumMs)
                current.copy(status = WorkStatus.RUNNING, sessionStartedAtMs = nowMs,
                    lunchAccumulatedMs = current.lunchMs(nowMs), lunchStartedAtMs = null,
                    lunchFinished = true) else current
            else -> current
        }
        TimerAction.INTERRUPT_LUNCH -> if (current.status == WorkStatus.LUNCH_BREAK)
            current.copy(status = WorkStatus.LUNCH_INTERRUPTED, sessionStartedAtMs = nowMs,
                lunchAccumulatedMs = current.lunchMs(nowMs), lunchStartedAtMs = null) else current
        TimerAction.RESUME_LUNCH -> if (current.status == WorkStatus.LUNCH_INTERRUPTED)
            current.copy(status = WorkStatus.LUNCH_BREAK, accumulatedMs = current.workedMs(nowMs),
                sessionStartedAtMs = null, lunchStartedAtMs = nowMs) else current
        TimerAction.FINISH -> WorkState()
    }
}
