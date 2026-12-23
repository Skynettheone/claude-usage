package io.github.skynettheone.gauge.data

import io.github.skynettheone.gauge.domain.Burn
import io.github.skynettheone.gauge.domain.LoggedEvent
import io.github.skynettheone.gauge.domain.NotifyState
import io.github.skynettheone.gauge.domain.UsageJson
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.diff
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** What the phone has kept about the past: the events behind Alerts and the use behind the chart. */
data class Records(val events: List<HistoryEntry> = emptyList(), val burn: Burn = Burn())

/** Turns each new snapshot into history. [record] returns the events, with which of them should notify. */
class Recorder(
    private val history: HistoryStore,
    private val burnStore: TextStore,
    private val sentStore: TextStore,
    private val settings: SettingsStore,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val state = MutableStateFlow(Records())
    val records: StateFlow<Records> = state.asStateFlow()

    private val lock = Mutex()

    suspend fun load() = lock.withLock { state.value = Records(history.entries(), burn()) }

    suspend fun record(prev: UsageSnapshot?, next: UsageSnapshot, now: Instant): List<LoggedEvent> = lock.withLock {
        val sent = sentStore.readJson() ?: NotifyState()
        val result = diff(prev, next, sent, settings.load().notify, now, zone())
        if (result.state != sent) sentStore.write(UsageJson.encodeToString(result.state))
        history.add(result.events.map { it.event }, now)
        val before = burn()
        val burn = before.record(next, now)
        if (burn != before) burnStore.write(UsageJson.encodeToString(burn))
        state.value = Records(history.entries(), burn)
        result.events
    }

    suspend fun clear() = lock.withLock {
        history.clear()
        burnStore.write("")
        sentStore.write("")
        state.value = Records()
    }

    private suspend fun burn(): Burn = burnStore.readJson() ?: Burn()
}
