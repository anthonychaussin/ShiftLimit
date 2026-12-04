package com.anthony.huitheures.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkStateTest {
    private val settings = TimerSettings()

    @Test fun overtimeContinuesPastGoal() {
        val state = WorkState(WorkStatus.RUNNING, sessionStartedAtMs = 0L)
        assertEquals(settings.goalMs + 7 * MINUTE_MS, state.workedMs(settings.goalMs + 7 * MINUTE_MS))
        assertEquals(7 * MINUTE_MS, state.overtimeMs(settings.goalMs + 7 * MINUTE_MS, settings))
    }

    @Test fun shortBreakIsPaidAndCanEndEarly() {
        val start = WorkState().transition(TimerAction.START, 0L, settings)
        val pause = start.transition(TimerAction.SHORT_BREAK, MINUTE_MS, settings, 10)
        assertEquals(6 * MINUTE_MS, pause.workedMs(6 * MINUTE_MS))
        assertEquals(5 * MINUTE_MS, pause.remainingShortBreakMs(6 * MINUTE_MS))
        assertEquals(WorkStatus.RUNNING, pause.normalize(11 * MINUTE_MS).status)
        assertEquals(WorkStatus.RUNNING, pause.transition(TimerAction.RESUME_WORK, 6 * MINUTE_MS, settings).status)
    }

    @Test fun interruptionDoesNotCountTowardsLunchMinimum() {
        var state = WorkState().transition(TimerAction.START, 0L, settings)
        state = state.transition(TimerAction.LUNCH_BREAK, 60 * MINUTE_MS, settings)
        state = state.transition(TimerAction.INTERRUPT_LUNCH, 10 * MINUTE_MS + 60 * MINUTE_MS, settings)
        assertEquals(10 * MINUTE_MS, state.lunchMs(90 * MINUTE_MS))
        assertEquals(80 * MINUTE_MS, state.workedMs(90 * MINUTE_MS))
        assertEquals(WorkStatus.LUNCH_INTERRUPTED,
            state.transition(TimerAction.RESUME_WORK, 90 * MINUTE_MS, settings).status)
        state = state.transition(TimerAction.RESUME_LUNCH, 90 * MINUTE_MS, settings)
        assertEquals(WorkStatus.LUNCH_BREAK,
            state.transition(TimerAction.RESUME_WORK, 100 * MINUTE_MS, settings).status)
        state = state.transition(TimerAction.RESUME_WORK, 110 * MINUTE_MS, settings)
        assertEquals(WorkStatus.RUNNING, state.status)
        assertEquals(30 * MINUTE_MS, state.lunchAccumulatedMs)
        assertTrue(state.lunchFinished)
    }

    @Test fun forecastUsesPlannedLunchUntilItIsFinished() {
        var state = WorkState().transition(TimerAction.START, 0L, settings)
        assertEquals(settings.goalMs + settings.lunchReminderMs, state.expectedEndAtMs(0L, settings))
        state = state.transition(TimerAction.LUNCH_BREAK, 60 * MINUTE_MS, settings)
        assertEquals(settings.goalMs + settings.lunchReminderMs, state.expectedEndAtMs(10 * MINUTE_MS + 60 * MINUTE_MS, settings))
        state = state.transition(TimerAction.RESUME_WORK, 90 * MINUTE_MS, settings)
        assertEquals(settings.goalMs + 30 * MINUTE_MS, state.expectedEndAtMs(90 * MINUTE_MS, settings))
    }

    @Test fun finishClearsOnlyDayAndSettingsCanBeValidated() {
        val state = WorkState().transition(TimerAction.START, 0L, settings)
        assertEquals(WorkState(), state.transition(TimerAction.FINISH, 10L, settings))
        val safe = TimerSettings(goalMinutes = 0, lunchMinimumMinutes = 40, lunchReminderMinutes = 20).validated()
        assertEquals(1, safe.goalMinutes)
        assertEquals(40, safe.lunchReminderMinutes)
        assertEquals(0, TimerSettings(maxReminderCount = -1).validated().maxReminderCount)
        assertEquals(5, TimerSettings(maxReminderCount = 8).validated().maxReminderCount)
        assertFalse(state.lunchFinished)
    }
}
