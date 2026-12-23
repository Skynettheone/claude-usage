package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.domain.Attention
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.Upcoming
import io.github.skynettheone.gauge.domain.alertIds
import io.github.skynettheone.gauge.domain.attention
import io.github.skynettheone.gauge.domain.formatMoment
import io.github.skynettheone.gauge.domain.laptopOffFor
import io.github.skynettheone.gauge.domain.pointsAhead
import io.github.skynettheone.gauge.domain.upcoming
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class OverviewTest {
    @Test
    fun alertsAreNamedByOccurrence() {
        fun ids(expires: Instant, seen: Instant) = alertIds(
            snapshot(account("a", loginExpiresAt = expires).copy(cloudBackup = CloudBackup.TokenInvalid)).copy(laptopLastSeen = seen), NOW,
        )
        val first = ids(NOW + 1.days, NOW - 2.hours)
        assertEquals(setOf("expiring a ${NOW + 1.days}", "token a", "laptop ${NOW - 2.hours}"), first)
        // A new expiry and a new time off are new alerts; a laptop that is sending isn't one.
        assertEquals(setOf("token a"), first intersect ids(NOW + 2.days, NOW - 1.hours))
        assertEquals(setOf("expired a ${NOW - 1.days}", "token a"), ids(NOW - 1.days, NOW))
    }

    private val fast = Limit(72.0, NOW + 5.days, 18.0, NOW + 11.hours, willLastToReset = false)

    @Test
    fun worstNeedsComeFirst() {
        val needs = attention(
            snapshot(
                account("a", sevenDay = Limit(10.0, NOW + 5.days)).copy(cloudBackup = CloudBackup.TokenInvalid),
                account("b", loginExpiresAt = NOW + 2.days),
                account("c", sevenDay = fast),
                account("d", loginExpiresAt = NOW - 1.hours),
            ),
            NOW,
        )
        assertEquals(
            listOf(
                Attention.LoginExpired("d", "d@example.com", NOW - 1.hours),
                Attention.RunsOut("c", 72.0, NOW + 11.hours, NOW + 5.days),
                Attention.LoginExpiring("b", "b@example.com", NOW + 2.days),
                Attention.NeedsToken("a"),
            ),
            needs,
        )
    }

    @Test
    fun quietWhenAllIsWell() {
        val fine = account("a", sevenDay = Limit(20.0, NOW + 5.days, 30.0, willLastToReset = true), loginExpiresAt = NOW + 4.days)
        assertTrue(attention(fine, NOW).isEmpty())
        // Already full, or the window has passed: nothing left to run out.
        assertTrue(attention(account("a", sevenDay = fast.copy(pct = 100.0)), NOW).isEmpty())
        assertTrue(attention(account("a", sevenDay = fast.copy(resetsAt = NOW - 1.hours)), NOW).isEmpty())
        // No token is the user's choice, not a problem.
        assertTrue(attention(fine.copy(cloudBackup = CloudBackup.None), NOW).isEmpty())
    }

    @Test
    fun comingUpListsBlockedAccountsAndResetsWithinADay() {
        val next = upcoming(
            snapshot(
                account("a", Limit(30.0, NOW + 3.hours), Limit(40.0, NOW + 5.days)),
                account("b", sevenDay = Limit(100.0, NOW + 3.days)),
                account("c", Limit(0.0, NOW + 1.hours)),
                account("d", Limit(50.0, NOW - 1.minutes)),
            ),
            NOW,
        )
        assertEquals(listOf(Upcoming("a", LimitKind.FiveHour, NOW + 3.hours), Upcoming("b", null, NOW + 3.days)), next)
    }

    @Test
    fun aPhoneWithoutInternetDoesNotBlameTheLaptop() {
        val s = snapshot().copy(laptopLastSeen = NOW - 5.minutes)
        assertNull(laptopOffFor(s, NOW + 7.hours))
        assertEquals(3.hours, laptopOffFor(s.copy(laptopLastSeen = NOW - 3.hours), NOW))
        assertNull(laptopOffFor(s.copy(laptopLastSeen = null), NOW))
    }

    @Test
    fun pointsAheadOnlyWhenItWontLast() {
        assertEquals(54, pointsAhead(fast))
        assertNull(pointsAhead(fast.copy(willLastToReset = true)))
        assertNull(pointsAhead(fast.copy(expectedPct = null)))
    }

    @Test
    fun moments() {
        val zone = TimeZone.UTC
        assertEquals("Today, 15:30", formatMoment(at("2026-12-21T15:30:00Z"), NOW, zone))
        assertEquals("Yesterday, 21:14", formatMoment(at("2026-12-20T21:14:00Z"), NOW, zone))
        assertEquals("Tomorrow, 08:30", formatMoment(at("2026-12-22T08:30:00Z"), NOW, zone))
        assertEquals("Dec 23, 19:30", formatMoment(at("2026-12-23T19:30:00Z"), NOW, zone))
    }
}
