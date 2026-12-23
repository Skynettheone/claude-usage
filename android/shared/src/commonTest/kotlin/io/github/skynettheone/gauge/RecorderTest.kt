package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.data.AppSettings
import io.github.skynettheone.gauge.data.HistoryStore
import io.github.skynettheone.gauge.data.Recorder
import io.github.skynettheone.gauge.data.SettingsStore
import io.github.skynettheone.gauge.data.WidgetPrefs
import io.github.skynettheone.gauge.domain.Burn
import io.github.skynettheone.gauge.domain.Event
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.NotifyKind
import io.github.skynettheone.gauge.domain.NotifyPrefs
import io.github.skynettheone.gauge.domain.UsageJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class RecorderTest {
    private fun week(pct: Int, at: Instant, resetsAt: Instant? = NOW + 5.days) =
        snapshot(account("a", sevenDay = Limit(pct.toDouble(), resetsAt)).copy(fetchedAt = at))

    private fun Burn.then(pct: Int, at: Instant, resetsAt: Instant? = NOW + 5.days) = record(week(pct, at, resetsAt), at)

    @Test
    fun useIsCountedFromTheFirstReading() {
        val burn = Burn().then(40, NOW).then(43, NOW + 10.minutes).then(43, NOW + 20.minutes).then(50, NOW + 1.hours)
        assertEquals(listOf(3.0, 7.0), burn.byHour("a", NOW + 1.hours).takeLast(2).map { it.second })
        assertEquals(10.0, burn.byDay("a", NOW, TimeZone.UTC).last().second)
    }

    @Test
    fun aRolledWindowCountsFromZero() {
        val burn = Burn().then(90, NOW, NOW + 1.hours).then(4, NOW + 2.hours, NOW + 7.days)
        assertEquals(4.0, burn.byHour("a", NOW + 2.hours).last().second)
        // An idle new window has no reset time yet.
        val idle = Burn().then(90, NOW, NOW + 1.hours).then(0, NOW + 2.hours, null).then(5, NOW + 3.hours, NOW + 7.days)
        assertEquals(5.0, idle.byHour("a", NOW + 3.hours).last().second)
    }

    @Test
    fun aSmallDipBetweenSourcesIsNotCountedTwice() {
        val burn = Burn().then(40, NOW).then(39, NOW + 10.minutes).then(40, NOW + 20.minutes, NOW + 5.days + 1.minutes)
        assertEquals(0.0, burn.byDay("a", NOW, TimeZone.UTC).sumOf { it.second })
    }

    @Test
    fun daysFollowThePhonesZone() {
        val late = at("2026-12-21T20:00:00Z")
        val burn = Burn().then(1, late - 1.minutes).then(5, late)
        val days = burn.byDay("a", late, TimeZone.of("Asia/Colombo"))
        assertEquals(7, days.size)
        assertEquals(LocalDate(2026, 12, 22) to 4.0, days.last())
    }

    @Test
    fun oldHoursAndRemovedAccountsAreDropped() {
        val burn = Burn().then(1, NOW).then(5, NOW + 1.hours).then(6, NOW + 9.days, NOW + 5.days)
        assertEquals(1, burn.hours.getValue("a").size)
        assertTrue(burn.record(snapshot(), NOW).hours.isEmpty())
    }

    @Test
    fun recordingSurvivesARestartAndClears() = runTest {
        val files = List(4) { MemoryStore() }
        fun recorder() =
            Recorder(HistoryStore(files[0]), files[1], files[2], SettingsStore(files[3])) { TimeZone.UTC }
        val first = week(80, NOW)
        val second = week(92, NOW + 10.minutes)
        recorder().record(null, first, NOW)
        val events = recorder().record(first, second, NOW + 10.minutes)
        assertEquals(listOf(Event.Past90("a", LimitKind.SevenDay, 92.0, NOW + 5.days)), events.map { it.event })
        assertTrue(events.single().notify)

        val again = recorder()
        again.load()
        assertEquals(1, again.records.value.events.size)
        assertEquals(12.0, again.records.value.burn.byHour("a", NOW + 10.minutes).last().second)
        // Already told, so not again in the same window.
        assertTrue(again.record(first, second, NOW + 20.minutes).isEmpty())

        again.clear()
        recorder().run {
            load()
            assertTrue(records.value.events.isEmpty() && records.value.burn.hours.isEmpty())
        }
    }

    @Test
    fun switchedOffKindsStayInTheHistoryOnly() = runTest {
        val settings = SettingsStore(MemoryStore())
        settings.update { it.copy(notify = NotifyPrefs(enabled = NotifyKind.entries.toSet() - NotifyKind.Past90)) }
        val recorder = Recorder(HistoryStore(MemoryStore()), MemoryStore(), MemoryStore(), settings) { TimeZone.UTC }
        val logged = recorder.record(week(80, NOW), week(92, NOW), NOW).single()
        assertEquals(false, logged.notify)
        assertEquals(1, recorder.records.value.events.size)
    }

    @Test
    fun `a see-through widget from an older version stays see-through`() {
        val old = UsageJson.decodeFromString<AppSettings>("""{"widget":{"seeThrough":true}}""")
        assertEquals(55, old.widget.opacity)
        assertEquals(100, UsageJson.decodeFromString<AppSettings>("{}").widget.opacity)
        val solid = UsageJson.encodeToString(old.copy(widget = old.widget.copy(opacity = 100)))
        assertEquals(100, UsageJson.decodeFromString<AppSettings>(solid).widget.opacity)
    }

    @Test
    fun settingsAreKeptAndABrokenFileFallsBack() = runTest {
        val file = MemoryStore()
        SettingsStore(file).update { it.copy(widget = WidgetPrefs(hidden = setOf("a"), order = listOf("b", "a"), ownOrder = true)) }
        assertEquals(WidgetPrefs(setOf("a"), listOf("b", "a"), true), SettingsStore(file).load().widget)
        assertEquals(AppSettings(), SettingsStore(MemoryStore("oops")).load())
    }
}
