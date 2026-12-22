package dev.owner.claudeusage

import dev.owner.claudeusage.domain.Attention
import dev.owner.claudeusage.domain.CloudBackup
import dev.owner.claudeusage.domain.Limit
import dev.owner.claudeusage.domain.LimitKind
import dev.owner.claudeusage.domain.Upcoming
import dev.owner.claudeusage.domain.attention
import dev.owner.claudeusage.domain.formatMoment
import dev.owner.claudeusage.domain.laptopOffFor
import dev.owner.claudeusage.domain.pointsAhead
import dev.owner.claudeusage.domain.upcoming
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class OverviewTest {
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
        // No token is the owner's choice, not a problem.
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
