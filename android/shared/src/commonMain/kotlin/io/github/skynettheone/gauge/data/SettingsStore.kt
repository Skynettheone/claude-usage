package io.github.skynettheone.gauge.data

import io.github.skynettheone.gauge.domain.NotifyPrefs
import io.github.skynettheone.gauge.domain.OrderMode
import io.github.skynettheone.gauge.domain.UsageJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * [dismissed] holds the ids of the alerts that were swiped off the Usage screen and are still going on.
 * [checkUpdates] lets the app ask GitHub for a newer version once a day.
 */
@Serializable
data class AppSettings(
    val notify: NotifyPrefs = NotifyPrefs(),
    val widget: WidgetPrefs = WidgetPrefs(),
    val dismissed: Set<String> = emptySet(),
    val checkUpdates: Boolean = true,
)

/** What a widget draws: whatever suits its size, or always the same. */
@Serializable
enum class WidgetLayout { Fits, Tiles, Every }

/**
 * [order] is the user's own order, used while [ownOrder] is on. Accounts that aren't in it come after it.
 * [opacity] and [textSize] are percentages. [seeThrough] is what [opacity] replaced, read from older settings.
 */
@Serializable
data class WidgetPrefs(
    val hidden: Set<String> = emptySet(),
    val order: List<String> = emptyList(),
    val ownOrder: Boolean = false,
    val showUsed: Boolean = false,
    private val seeThrough: Boolean = false,
    val opacity: Int = if (seeThrough) 55 else 100,
    val textSize: Int = 100,
    val layout: WidgetLayout = WidgetLayout.Fits,
    val showHeader: Boolean = true,
    val showBest: Boolean = true,
) {
    val mode get() = if (ownOrder) OrderMode.Custom(order) else OrderMode.MostUsable
}

class SettingsStore(private val store: TextStore) {
    private val state = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = state.asStateFlow()

    private val lock = Mutex()
    private var loaded = false

    suspend fun load(): AppSettings = lock.withLock { read() }

    suspend fun update(change: (AppSettings) -> AppSettings) = lock.withLock {
        val next = change(read())
        state.value = next
        store.write(UsageJson.encodeToString(next))
    }

    private suspend fun read(): AppSettings {
        if (!loaded) {
            state.value = store.readJson() ?: AppSettings()
            loaded = true
        }
        return state.value
    }
}
