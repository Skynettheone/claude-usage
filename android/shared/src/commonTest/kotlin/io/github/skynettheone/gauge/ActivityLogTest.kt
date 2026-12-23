package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.data.ActivityLog
import io.github.skynettheone.gauge.data.AppSettings
import io.github.skynettheone.gauge.data.LogKind
import io.github.skynettheone.gauge.data.RefreshReason
import io.github.skynettheone.gauge.data.RefreshResult
import io.github.skynettheone.gauge.data.WidgetPrefs
import io.github.skynettheone.gauge.data.changes
import io.github.skynettheone.gauge.domain.Event
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.NotifyKind
import io.github.skynettheone.gauge.domain.NotifyPrefs
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.ui.notification
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class ActivityLogTest {
    private val store = MemoryStore()
    private val log = ActivityLog(store) { NOW }

    @Test
    fun `a refresh says why it ran and what came back`() = runTest {
        log.refreshed(RefreshReason.ByHand, RefreshResult.Ok, snapshot(account("alpha")))
        log.refreshed(RefreshReason.Background, RefreshResult.Offline, null)
        assertEquals(
            listOf("No internet" to "In the background", "Refreshed" to "By hand, 1 account from the laptop"),
            log.entries.value.map { it.title to it.detail },
        )
        assertEquals(LogKind.Failure, log.entries.value.first().kind)
    }

    @Test
    fun `it survives a restart, keeps the newest 300 and can be cleared and restored`() = runTest {
        repeat(310) { log.add(LogKind.Setting, "change $it") }
        val again = ActivityLog(store) { NOW }.apply { load() }
        assertEquals(300, again.entries.value.size)
        assertEquals("change 309", again.entries.value.first().title)
        val old = again.clear()
        assertEquals(emptyList(), again.entries.value)
        again.restore(old)
        assertEquals(300, again.entries.value.size)
    }

    @Test
    fun `changed settings are named one by one`() {
        val old = AppSettings()
        val new = AppSettings(
            NotifyPrefs(NotifyKind.entries.toSet() - NotifyKind.RunningOut),
            WidgetPrefs(hidden = setOf("bravo"), order = listOf("bravo"), ownOrder = true, showUsed = true, opacity = 40, showBest = false),
        )
        assertEquals(
            listOf("Running out early notifications off", "Accounts in my order", "bravo hidden from widgets", "Numbers show % used", "Widget opacity 40%", "Widget best account off"),
            changes(old, new),
        )
        assertEquals(emptyList(), changes(new, new.copy(dismissed = setOf("token alpha"))))
    }

    @Test
    fun `notifications name the account and what happened`() {
        val now = snapshot(
            account("alpha", Limit(0.0, NOW + 5.hours), Limit(20.0)),
            account("bravo", sevenDay = Limit(72.0, NOW + 5.days)),
        )
        fun words(e: Event) = e.notification(now, NOW, TimeZone.UTC)?.let { it.title to it.text }
        val fresh = words(Event.UsableAgain("alpha", LimitKind.FiveHour, null))!!
        assertEquals("alpha is fresh again", fresh.first)
        assertEquals(true, fresh.second.startsWith("5h reset. 100% left until "), fresh.second)
        assertEquals(
            "bravo is running out early" to "7d is at 72% with 5 days left. alpha has the most room.",
            words(Event.RunningOutEarly("bravo", 72.0, null, NOW + 5.days)),
        )
        assertEquals("bravo passed 90% of 7d", words(Event.Past90("bravo", LimitKind.SevenDay, 91.0, null))!!.first)
        assertEquals("alpha login expires in 2 days", words(Event.LoginExpiring("alpha", NOW + 2.days))!!.first)
        assertNull(words(Event.SourceChanged(Source.Cloud)))
    }
}
