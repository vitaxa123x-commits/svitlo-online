package com.averyanov.svitloonline

import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.model.PowerState
import com.averyanov.svitloonline.data.model.SchedulePayload
import com.averyanov.svitloonline.data.model.TimeInterval
import com.averyanov.svitloonline.data.network.GitHubUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ScheduleCalculatorTest {

    @Test
    fun `hides past intervals and trims current interval`() {
        val payload = SchedulePayload(
            queues = mapOf(
                "1.1" to listOf(
                    TimeInterval("00:00", "08:00", "on"),
                    TimeInterval("08:00", "12:00", "off"),
                    TimeInterval("12:00", "16:00", "on"),
                    TimeInterval("16:00", "20:00", "off"),
                    TimeInterval("20:00", "24:00", "on")
                )
            )
        )
        val summary = ScheduleCalculator.calculateSummary(
            payload = payload,
            queue = "1.1",
            now = LocalTime.of(10, 30)
        )
        assertEquals(PowerState.OFF, summary.currentState)
        assertEquals(4, summary.upcomingIntervals.size)
        assertEquals("10:30", summary.upcomingIntervals.first().startLabel)
        assertEquals("12:00", summary.nextPowerOnLabel)
        assertEquals(90, summary.minutesToNextOn)
        assertEquals("16:00", summary.nextPowerOffLabel)
    }

    @Test
    fun `detects schedule shift when intervals change`() {
        val oldPayload = SchedulePayload(
            queues = mapOf("1.1" to listOf(TimeInterval("10:00", "14:00", "off")))
        )
        val newPayload = SchedulePayload(
            queues = mapOf("1.1" to listOf(TimeInterval("10:00", "15:00", "off")))
        )
        assertTrue(ScheduleCalculator.detectScheduleShift(oldPayload, newPayload, "1.1"))
    }

    @Test
    fun `overnight quiet hours wrap around midnight`() {
        assertTrue(ScheduleCalculator.isInHourRange(23, 23, 7))
        assertTrue(ScheduleCalculator.isInHourRange(3, 23, 7))
        assertFalse(ScheduleCalculator.isInHourRange(8, 23, 7))
    }

    @Test
    fun `ukrainian remaining formatting`() {
        assertEquals("23 хвилини", ScheduleCalculator.formatRemainingUkrainian(23))
        assertEquals("1 година 15 хвилин", ScheduleCalculator.formatRemainingUkrainian(75))
    }

    @Test
    fun `version comparison works for semver`() {
        assertTrue(GitHubUpdater.isVersionNewer("1.0.1", "1.0.0"))
        assertFalse(GitHubUpdater.isVersionNewer("1.0.0", "1.0.0"))
        assertFalse(GitHubUpdater.isVersionNewer("0.9.9", "1.0.0"))
    }
}
