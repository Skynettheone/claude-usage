package io.github.skynettheone.gauge.data

import io.github.skynettheone.gauge.domain.Pairing
import io.github.skynettheone.gauge.domain.UsageJson
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.decodeSnapshot
import io.github.skynettheone.gauge.domain.laptopOffFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** One small text file. */
interface TextStore {
    suspend fun read(): String?
    suspend fun write(text: String)
}

/** Null when nothing is saved, or when it was written by another version or cut short. */
internal suspend inline fun <reified T> TextStore.readJson(): T? = read()?.let { text ->
    try {
        UsageJson.decodeFromString<T>(text)
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** Where the pairing is kept. On Android the key is encrypted with the Keystore. */
interface KeyVault {
    suspend fun load(): Pairing?
    suspend fun save(pairing: Pairing)
    suspend fun clear()
}

@Serializable
data class CachedSnapshot(val snapshot: UsageSnapshot, val fetchedLocallyAt: Instant)

// The laptop looks for a request every minute, and its push takes a while to reach the phone.
private const val LOOKS = 10

enum class RefreshResult { Ok, Offline, Unreachable, Unauthorized, NotPaired }

/** The last good response. A failed refresh never replaces it. [onFresh] sees each new one beside the one before. */
class UsageRepository(
    private val api: UsageApi,
    private val vault: KeyVault,
    private val store: TextStore,
    private val isOnline: () -> Boolean,
    private val now: () -> Instant = Clock.System::now,
    private val lookEvery: Duration = 15.seconds,
    private val onFresh: suspend (prev: UsageSnapshot?, next: UsageSnapshot, now: Instant) -> Unit = { _, _, _ -> },
) {
    private val state = MutableStateFlow<CachedSnapshot?>(null)
    val cached: StateFlow<CachedSnapshot?> = state.asStateFlow()

    // The app, the widget and the background job can all ask at once.
    private val lock = Mutex()

    suspend fun isPaired(): Boolean = vault.load() != null

    /** Reads the saved response, so the screen has numbers before the network answers. */
    suspend fun load() {
        // A refresh holds the lock while it waits for the network, and numbers already read shouldn't wait with it.
        if (state.value != null) return
        lock.withLock { if (state.value == null) state.value = store.readJson() }
    }

    suspend fun refresh(): RefreshResult = lock.withLock {
        fetch(vault.load() ?: return@withLock RefreshResult.NotPaired)
    }

    /**
     * After a [refresh], asks the laptop for newer numbers and waits until they are in. False when they didn't
     * come, null when there was no use in asking: the laptop is off, or the Worker can't pass it on.
     */
    suspend fun refreshFromLaptop(): Boolean? {
        val pairing = vault.load() ?: return null
        val shown = state.value?.snapshot ?: return null
        if (laptopOffFor(shown, shown.generatedAt) != null) return null
        val asked = try {
            api.askLaptop(pairing)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        repeat(LOOKS) {
            delay(lookEvery)
            if (refresh() == RefreshResult.NotPaired) return null
            if ((state.value?.snapshot?.laptopLastSeen ?: Instant.DISTANT_PAST) > asked) return true
        }
        return false
    }

    /** Pairs with a Worker, keeping the pairing only when it answers with usage. */
    suspend fun connect(pairing: Pairing): RefreshResult = lock.withLock {
        fetch(pairing).also { if (it == RefreshResult.Ok) vault.save(pairing) }
    }

    /** Forgets the pairing and the saved numbers. */
    suspend fun disconnect() = lock.withLock {
        vault.clear()
        store.write("")
        state.value = null
    }

    private suspend fun fetch(pairing: Pairing): RefreshResult {
        val response = try {
            api.usage(pairing)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return if (isOnline()) RefreshResult.Unreachable else RefreshResult.Offline
        }
        return when (response) {
            UsageApi.Response.Unauthorized -> RefreshResult.Unauthorized
            UsageApi.Response.Failed -> RefreshResult.Unreachable
            is UsageApi.Response.Body -> {
                val snapshot = try {
                    decodeSnapshot(response.text)
                } catch (_: IllegalArgumentException) {
                    return RefreshResult.Unreachable // e.g. a Wi-Fi login page
                }
                val fresh = CachedSnapshot(snapshot, now())
                val before = state.value?.snapshot
                store.write(UsageJson.encodeToString(fresh))
                state.value = fresh
                onFresh(before, snapshot, fresh.fetchedLocallyAt)
                RefreshResult.Ok
            }
        }
    }
}
