package io.github.skynettheone.gauge.data

import io.github.skynettheone.gauge.domain.Event
import io.github.skynettheone.gauge.domain.UsageJson
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

private val KEEP = 14.days

@Serializable
data class HistoryEntry(val at: Instant, val event: Event)

/** The on-phone event log behind the Alerts screen, newest first, kept 14 days. */
class HistoryStore(private val store: TextStore) {
    private val lock = Mutex()

    suspend fun entries(): List<HistoryEntry> = lock.withLock { read() }

    suspend fun add(events: List<Event>, now: Instant) = lock.withLock {
        if (events.isEmpty()) return@withLock
        val kept = (events.map { HistoryEntry(now, it) } + read()).filter { now - it.at <= KEEP }
        store.write(UsageJson.encodeToString(kept))
    }

    suspend fun clear() = lock.withLock { store.write("") }

    private suspend fun read(): List<HistoryEntry> = store.readJson<List<HistoryEntry>>().orEmpty()
}
