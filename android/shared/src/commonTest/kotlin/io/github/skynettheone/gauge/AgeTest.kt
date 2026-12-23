package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.domain.formatAge
import io.github.skynettheone.gauge.domain.formatCountdown
import io.github.skynettheone.gauge.domain.formatReset
import io.github.skynettheone.gauge.domain.isStale
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class AgeTest {
    @Test
    fun ages() {
        fun age(d: Duration) = formatAge(NOW - d, NOW)
        assertEquals("now", age(59.seconds))
        assertEquals("2 min ago", age(2.minutes))
        assertEquals("59 min ago", age(59.minutes + 59.seconds))
        assertEquals("3 h ago", age(3.hours + 50.minutes))
        assertEquals("2 d ago", age(2.days + 5.hours))
        assertEquals("now", age((-5).minutes)) // the phone's clock runs behind
    }

    @Test
    fun resets() {
        val colombo = FixedOffsetTimeZone(UtcOffset(hours = 5, minutes = 30))
        assertEquals("23:30", formatReset(at("2026-12-21T18:00:00Z"), NOW, colombo))
        // Tomorrow in Colombo, still today in UTC.
        assertEquals("Dec 22", formatReset(at("2026-12-21T19:00:00Z"), NOW, colombo))
        assertEquals("05:05", formatReset(at("2026-12-22T05:05:00Z"), at("2026-12-22T01:00:00Z"), TimeZone.UTC))
        assertEquals("probably reset", formatReset(NOW - 1.seconds, NOW, colombo))
        assertEquals("idle", formatReset(null, NOW, colombo))
    }

    @Test
    fun countdowns() {
        assertEquals("2d 17h", formatCountdown(NOW + 2.days + 17.hours + 20.minutes, NOW))
        assertEquals("3h 29m", formatCountdown(NOW + 3.hours + 29.minutes, NOW))
        assertEquals("29m", formatCountdown(NOW + 29.minutes, NOW))
        assertEquals("1m", formatCountdown(NOW + 10.seconds, NOW))
        assertEquals("now", formatCountdown(NOW - 10.minutes, NOW))
    }

    @Test
    fun staleOnlyAfterSixHours() {
        assertFalse(isStale(NOW - 6.hours, NOW))
        assertTrue(isStale(NOW - 6.hours - 1.seconds, NOW))
    }
}
