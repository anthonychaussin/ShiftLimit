package com.anthony.huitheures.model

const val MINUTE_MS = 60_000L

enum class WorkStatus { NOT_STARTED, RUNNING, SHORT_BREAK, LUNCH_BREAK, LUNCH_INTERRUPTED }

data class TimerSettings(
    val goalMinutes: Int = 480,
    val warningMinutes: Int = 5,
    val lunchMinimumMinutes: Int = 30,
    val lunchReminderMinutes: Int = 60,
    val notificationsEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val maxReminderCount: Int = 1
) {
    val goalMs get() = goalMinutes * MINUTE_MS
    val warningMs get() = warningMinutes * MINUTE_MS
    val lunchMinimumMs get() = lunchMinimumMinutes * MINUTE_MS
    val lunchReminderMs get() = lunchReminderMinutes * MINUTE_MS

    fun validated() = copy(
        goalMinutes = goalMinutes.coerceIn(1, 1439),
        warningMinutes = warningMinutes.coerceIn(0, minOf(120, goalMinutes.coerceIn(1, 1439) - 1)),
        lunchMinimumMinutes = lunchMinimumMinutes.coerceIn(1, 240),
        lunchReminderMinutes = lunchReminderMinutes.coerceIn(lunchMinimumMinutes.coerceIn(1, 240), 480),
        maxReminderCount = maxReminderCount.coerceIn(0, 5)
    )
}

data class WorkState(
    val status: WorkStatus = WorkStatus.NOT_STARTED,
    val accumulatedMs: Long = 0L,
    val sessionStartedAtMs: Long? = null,
    val lunchAccumulatedMs: Long = 0L,
    val lunchStartedAtMs: Long? = null,
    val lunchFinished: Boolean = false,
    val shortBreakStartedAtMs: Long? = null,
    val shortBreakDurationMs: Long = 0L
) {
    fun workedMs(nowMs: Long): Long = accumulatedMs +
        if (status == WorkStatus.RUNNING || status == WorkStatus.SHORT_BREAK || status == WorkStatus.LUNCH_INTERRUPTED) {
            (nowMs - (sessionStartedAtMs ?: nowMs)).coerceAtLeast(0L)
        } else 0L

    fun lunchMs(nowMs: Long): Long = lunchAccumulatedMs +
        if (status == WorkStatus.LUNCH_BREAK) {
            (nowMs - (lunchStartedAtMs ?: nowMs)).coerceAtLeast(0L)
        } else 0L

    fun remainingMs(nowMs: Long, settings: TimerSettings): Long =
        (settings.goalMs - workedMs(nowMs)).coerceAtLeast(0L)

    fun overtimeMs(nowMs: Long, settings: TimerSettings): Long =
        (workedMs(nowMs) - settings.goalMs).coerceAtLeast(0L)

    fun remainingShortBreakMs(nowMs: Long): Long =
        (shortBreakDurationMs - (nowMs - (shortBreakStartedAtMs ?: nowMs))).coerceAtLeast(0L)

    fun expectedEndAtMs(nowMs: Long, settings: TimerSettings): Long? {
        if (status == WorkStatus.NOT_STARTED) return null
        val plannedLunch = if (lunchFinished) 0L
            else (settings.lunchReminderMs - lunchMs(nowMs)).coerceAtLeast(0L)
        return nowMs + remainingMs(nowMs, settings) + plannedLunch
    }

    fun normalize(nowMs: Long): WorkState =
        if (status == WorkStatus.SHORT_BREAK && remainingShortBreakMs(nowMs) == 0L) {
            copy(status = WorkStatus.RUNNING, shortBreakStartedAtMs = null, shortBreakDurationMs = 0L)
        } else this
}
