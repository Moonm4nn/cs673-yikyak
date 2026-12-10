package edu.cs673.yikyak_clone.data.util

import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class DateTimeFunctionsTest {

    private val now = Instant
        .parse("2026-12-10T12:00:00Z")
        .toEpochMilliseconds()

    private fun formatAge(seconds: Long): String {
        val createdAt = Instant.fromEpochMilliseconds(
            now - seconds * 1000
        )

        return relativeTimeText(createdAt, now)
    }

    @Test
    fun recentPostShowsJustNow() {
        assertEquals("Just now", formatAge(0))
        assertEquals("Just now", formatAge(59))
    }

    @Test
    fun postAgeIsDisplayedInMinutes() {
        assertEquals("1m ago", formatAge(60))
        assertEquals("59m ago", formatAge(3599))
    }

    @Test
    fun postAgeIsDisplayedInHours() {
        assertEquals("1h ago", formatAge(3600))
        assertEquals("23h ago", formatAge(86399))
    }

    @Test
    fun postAgeIsDisplayedInDays() {
        assertEquals("1d ago", formatAge(86400))
        assertEquals("6d ago", formatAge(604799))
    }

    @Test
    fun futureTimestampDoesNotShowNegativeAge() {
        assertEquals("Just now", formatAge(-60))
    }

    @Test
    fun olderPostUsesFullDate() {
        val createdAt = Instant.fromEpochMilliseconds(
            now - 604800000L
        )

        assertEquals(
            instantToText(createdAt),
            relativeTimeText(createdAt, now)
        )
    }
}