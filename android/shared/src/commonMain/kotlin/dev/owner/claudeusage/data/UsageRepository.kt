package dev.owner.claudeusage.data

import dev.owner.claudeusage.domain.UsageJson
import dev.owner.claudeusage.domain.UsageSnapshot
import dev.owner.claudeusage.domain.decodeSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

/** One small text file. */
interface TextStore {
    suspend fun read(): String?
    suspend fun write(text: String)
}

@Serializable
data class CachedSnapshot(val snapshot: UsageSnapshot, val fetchedLocallyAt: Instant)

enum class RefreshResult { Ok, Offline, Unreachable, Unauthorized, NotPaired }

/** The last good response. A failed refresh never replaces it. */
class UsageRepository(
    private val api: UsageApi,
    private val store: TextStore,
    private val isOnline: () -> Boolean,
    private val now: () -> Instant = Clock.System::now,
) {
    private val state = MutableStateFlow<CachedSnapshot?>(null)
    val cached: StateFlow<CachedSnapshot?> = state.asStateFlow()

    // The app, the widget and the background job can all ask at once.
    private val lock = Mutex()

    /** Reads the saved response, so the screen has numbers before the network answers. */
    suspend fun load() = lock.withLock {
        if (state.value == null) {
            state.value = store.read()?.let { text ->
                try {
                    UsageJson.decodeFromString<CachedSnapshot>(text)
                } catch (_: IllegalArgumentException) {
                    null // written by another version, or cut short; the next refresh replaces it
                }
            }
        }
    }

    suspend fun refresh(): RefreshResult = lock.withLock {
        val response = try {
            api.usage()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withLock if (isOnline()) RefreshResult.Unreachable else RefreshResult.Offline
        }
        when (response) {
            UsageApi.Response.NotPaired -> RefreshResult.NotPaired
            UsageApi.Response.Unauthorized -> RefreshResult.Unauthorized
            UsageApi.Response.Failed -> RefreshResult.Unreachable
            is UsageApi.Response.Body -> {
                val snapshot = try {
                    decodeSnapshot(response.text)
                } catch (_: IllegalArgumentException) {
                    return@withLock RefreshResult.Unreachable // e.g. a Wi-Fi login page
                }
                val fresh = CachedSnapshot(snapshot, now())
                store.write(UsageJson.encodeToString(fresh))
                state.value = fresh
                RefreshResult.Ok
            }
        }
    }
}
