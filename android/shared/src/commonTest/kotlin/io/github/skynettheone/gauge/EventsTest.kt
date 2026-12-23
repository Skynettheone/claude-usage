package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.data.HistoryStore
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.Event
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.LoggedEvent
import io.github.skynettheone.gauge.domain.NotifyKind
import io.github.skynettheone.gauge.domain.NotifyPrefs
import io.github.skynettheone.gauge.domain.NotifyState
import io.github.skynettheone.gauge.domain.QuietHours
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.diff
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class EventsTest {
    private var state = NotifyState()
    private var prefs = NotifyPrefs()

    private fun run(prev: UsageSnapshot?, next: UsageSnapshot, now: Instant = NOW): List<LoggedEvent> {
        val result = diff(prev, next, state, prefs, now, TimeZone.UTC)
        state = result.state
        return result.events
    }

    private fun five(pct: Int, reset: Instant? = NOW + 2.hours) =
        snapshot(account("a", fiveHour = Limit(pct.toDouble(), reset)))

    private fun seven(pct: Int, lasts: Boolean?) =
        snapshot(account("a", sevenDay = Limit(pct.toDouble(), NOW + 5.days, 18.0, NOW + 8.hours, lasts)))

    @Test
    fun aFullLimitThatResetsIsUsableAgainOnce() {
        val before = five(100, NOW - 1.minutes)
        val after = five(4, NOW + 5.hours)
        val expected = LoggedEvent(Event.UsableAgain("a", LimitKind.FiveHour, NOW + 5.hours), notify = true)
        assertEquals(listOf(expected), run(before, after))
        assertEquals(emptyList(), run(before, after))
    }

    @Test
    fun notUsableAgainWhileAnotherLimitIsFullOrDataIsMissing() {
        val full7 = Limit(100.0, NOW + 2.days)
        val before = snapshot(account("a", Limit(100.0, NOW - 1.minutes), full7))
        assertTrue(run(before, snapshot(account("a", Limit(0.0), full7))).none { it.event is Event.UsableAgain })
        assertTrue(run(before, snapshot(account("a"))).isEmpty())
    }

    @Test
    fun past90OncePerWindow() {
        val first = run(five(88), five(91)).single()
        assertEquals(Event.Past90("a", LimitKind.FiveHour, 91.0, NOW + 2.hours), first.event)
        assertTrue(first.notify)
        assertTrue(run(five(91), five(95)).isEmpty())
        // Dips and crosses again in the same window; laptop and cloud report the reset a second apart.
        assertTrue(run(five(89), five(92, NOW + 2.hours + 1.seconds)).isEmpty())
        // The phone was off, so the next window is first seen already past 90.
        val next = run(five(95), five(93, NOW + 7.hours), NOW + 3.hours)
        assertEquals(1, next.count { it.event is Event.Past90 })
    }

    @Test
    fun runningOutEarlyAtMostTwiceADay() {
        val first = run(seven(70, true), seven(72, false)).single()
        assertEquals(Event.RunningOutEarly("a", 72.0, NOW + 8.hours, NOW + 5.days), first.event)
        assertTrue(run(seven(72, false), seven(73, false)).isEmpty())
        assertEquals(1, run(seven(72, true), seven(73, false)).size)
        assertEquals(0, run(seven(72, true), seven(73, false)).size)
        assertEquals(1, run(seven(72, true), seven(73, false), NOW + 1.days).size)
    }

    @Test
    fun loginExpiringOncePerDayEvenOnTheFirstSnapshot() {
        val s = snapshot(account("a", loginExpiresAt = NOW + 2.days))
        assertEquals(Event.LoginExpiring("a", NOW + 2.days), run(null, s).single().event)
        assertTrue(run(s, s, NOW + 1.hours).isEmpty())
        assertEquals(1, run(s, s, NOW + 1.days).size)
        assertTrue(run(s, s, NOW + 3.days).isEmpty()) // already expired
        assertTrue(run(null, snapshot(account("b", loginExpiresAt = NOW + 4.days))).isEmpty())
    }

    @Test
    fun quietHoursLogWithoutNotifyingAndHoldTheLoginReminder() {
        prefs = NotifyPrefs(quiet = QuietHours(LocalTime(23, 0), LocalTime(7, 0)))
        val night = at("2026-12-21T02:00:00Z")
        assertEquals(listOf(false), run(five(88), five(91), night).map { it.notify })
        val login = snapshot(account("b", loginExpiresAt = NOW + 2.days))
        assertTrue(run(null, login, night).isEmpty())
        assertEquals(listOf(true), run(login, login, at("2026-12-21T07:00:00Z")).map { it.notify })
    }

    @Test
    fun aSwitchedOffKindOnlySilencesItself() {
        prefs = NotifyPrefs(enabled = NotifyKind.entries.toSet() - NotifyKind.Past90)
        assertEquals(listOf(false), run(five(88), five(91)).map { it.notify })
        assertEquals(listOf(true), run(seven(70, true), seven(72, false)).map { it.notify })
    }

    @Test
    fun historyOnlyEvents() {
        val before = five(50, NOW - 1.minutes)
        val reset = LoggedEvent(Event.Reset("a", LimitKind.FiveHour), notify = false)
        assertEquals(listOf(reset), run(before, five(3, NOW + 5.hours)))
        assertEquals(listOf(reset), run(before, five(0, null)))
        val base = account("a")
        assertEquals(
            listOf(LoggedEvent(Event.SourceChanged(Source.Cloud), notify = false)),
            run(snapshot(base), snapshot(base.copy(source = Source.Cloud))),
        )
        assertEquals(
            listOf(LoggedEvent(Event.TokenRejected("a"), notify = false)),
            run(snapshot(base), snapshot(base.copy(cloudBackup = CloudBackup.TokenInvalid))),
        )
    }

    @Test
    fun anAccountSeenForTheFirstTimeIsQuiet() {
        assertTrue(run(snapshot(), five(95)).isEmpty())
        assertTrue(run(null, five(95)).isEmpty())
    }

    @Test
    fun historyKeepsFourteenDaysNewestFirstAcrossRestarts() = runTest {
        val file = MemoryStore()
        val past90 = Event.Past90("a", LimitKind.SevenDay, 91.0, NOW + 1.hours)
        HistoryStore(file).add(listOf(Event.SourceChanged(Source.Cloud)), NOW - 15.days)
        HistoryStore(file).add(listOf(Event.TokenRejected("a")), NOW - 13.days)
        HistoryStore(file).add(listOf(past90), NOW)
        assertEquals(listOf(past90, Event.TokenRejected("a")), HistoryStore(file).entries().map { it.event })
    }

    @Test
    fun aBrokenHistoryFileStartsEmpty() = runTest {
        assertEquals(emptyList(), HistoryStore(MemoryStore("oops")).entries())
    }
}
