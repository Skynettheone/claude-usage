package dev.owner.claudeusage.data

import dev.owner.claudeusage.domain.Event
import dev.owner.claudeusage.domain.UsageJson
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

    private suspend fun read(): List<HistoryEntry> = try {
        store.read()?.let { UsageJson.decodeFromString<List<HistoryEntry>>(it) }.orEmpty()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }
}
