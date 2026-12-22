package dev.owner.claudeusage.data

import dev.owner.claudeusage.domain.NotifyPrefs
import dev.owner.claudeusage.domain.OrderMode
import dev.owner.claudeusage.domain.UsageJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** [dismissed] holds the ids of the alerts that were swiped off the Usage screen and are still going on. */
@Serializable
data class AppSettings(
    val notify: NotifyPrefs = NotifyPrefs(),
    val widget: WidgetPrefs = WidgetPrefs(),
    val dismissed: Set<String> = emptySet(),
)

/** [order] is the owner's own order, used while [ownOrder] is on. Accounts that aren't in it come after it. */
@Serializable
data class WidgetPrefs(
    val hidden: Set<String> = emptySet(),
    val order: List<String> = emptyList(),
    val ownOrder: Boolean = false,
    val showUsed: Boolean = false,
    val seeThrough: Boolean = false,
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
