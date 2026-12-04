package com.anthony.huitheures.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WorkDayTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    @Test
    fun nextMidnightIsTheNextLocalDay() {
        val now = Instant.parse("2026-11-24T09:00:00Z").toEpochMilli()
        val midnight = nextLocalMidnightMs(now, berlin)
        assertEquals(Instant.parse("2026-11-24T23:00:00Z").toEpochMilli(), midnight)
        assertTrue(localEpochDay(midnight, berlin) > localEpochDay(now, berlin))
    }

    @Test
    fun nextMidnightFollowsDaylightSavingTime() {
        val now = Instant.parse("2026-03-28T23:30:00Z").toEpochMilli()
        assertEquals(
            Instant.parse("2026-03-29T22:00:00Z").toEpochMilli(),
            nextLocalMidnightMs(now, berlin)
        )
    }
}
