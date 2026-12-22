package dev.owner.claudeusage.ui

import dev.owner.claudeusage.data.AppSettings
import dev.owner.claudeusage.data.Recorder
import dev.owner.claudeusage.data.RefreshResult
import dev.owner.claudeusage.data.SettingsStore
import dev.owner.claudeusage.data.UsageRepository
import dev.owner.claudeusage.domain.alertIds
import dev.owner.claudeusage.ui.components.Tab
import dev.owner.claudeusage.ui.setup.PairingFlow
import dev.owner.claudeusage.ui.setup.PairingState
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A screen, or for [Setup] the few that make up pairing. */
sealed interface Place {
    data object Loading : Place
    data object Setup : Place
    data class Main(val tab: Tab) : Place
    data class Account(val alias: String) : Place
    data object Cloud : Place
    data object Widgets : Place
    data object Disconnect : Place
}

/**
 * What the app shows, kept outside the activity so turning the phone doesn't lose it.
 * [onPaired] starts the background refresh and [onDisconnected] stops it.
 */
class GaugeModel(
    private val repository: UsageRepository,
    private val recorder: Recorder,
    private val settingsStore: SettingsStore,
    private val scope: CoroutineScope,
    private val onPaired: () -> Unit,
    private val onDisconnected: () -> Unit,
) {
    val pairing = PairingFlow(repository)
    val cached = repository.cached
    val records = recorder.records
    val settings = settingsStore.settings

    // The open screens, the one on top last. Never empty.
    private val stack = MutableStateFlow<List<Place>>(listOf(Place.Loading))
    val places: StateFlow<List<Place>> = stack.asStateFlow()

    private val busy = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = busy.asStateFlow()

    private val result = MutableStateFlow<RefreshResult?>(null)
    val lastResult: StateFlow<RefreshResult?> = result.asStateFlow()

    /** The app came to the front. */
    fun opened() {
        scope.launch {
            if (stack.value.last() == Place.Loading) {
                repository.load()
                settingsStore.load()
                recorder.load()
                stack.value = listOf(if (repository.isPaired()) Place.Main(Tab.Usage) else Place.Setup)
            }
            if (stack.value.first() is Place.Main) {
                onPaired()
                refresh()
            }
        }
    }

    fun refresh() {
        if (busy.value) return
        busy.value = true
        scope.launch {
            try {
                result.value = repository.refresh()
                if (result.value == RefreshResult.Ok) forgetFinishedAlerts()
            } finally {
                busy.value = false
            }
        }
    }

    /** Takes an alert off the Usage screen. It stays on Alerts while it lasts. */
    fun dismiss(id: String) = change { it.copy(dismissed = it.dismissed + id) }

    /** Takes the last refresh's failure off the screen, until another refresh fails. */
    fun dismissProblem() {
        result.value = null
    }

    private suspend fun forgetFinishedAlerts() {
        val current = alertIds(cached.value?.snapshot ?: return, Clock.System.now())
        if (!current.containsAll(settings.value.dismissed)) {
            settingsStore.update { it.copy(dismissed = it.dismissed intersect current) }
        }
    }

    fun open(place: Place) {
        if (stack.value.last() != place) stack.value += place
    }

    fun openTab(tab: Tab) {
        stack.value = listOf(Place.Main(tab))
    }

    /** True while [back] has somewhere to go; otherwise the phone's back button leaves the app. */
    fun canGoBack(places: List<Place>, pairing: PairingState): Boolean = when (val top = places.last()) {
        Place.Setup -> places.size > 1 || (pairing !is PairingState.Start && pairing !is PairingState.Connected)
        is Place.Main -> top.tab != Tab.Usage
        else -> places.size > 1
    }

    fun back() {
        val top = stack.value.last()
        when {
            top == Place.Setup && pairing.state.value is PairingState.Connected -> openTab(Tab.Usage)
            top == Place.Setup && pairing.state.value is PairingState.Checking -> {}
            top == Place.Setup && pairing.state.value !is PairingState.Start -> pairing.back()
            top is Place.Main -> openTab(Tab.Usage)
            stack.value.size > 1 -> stack.value = stack.value.dropLast(1)
        }
    }

    fun scanned(code: String) {
        scope.launch { pairing.submit(code); startIfConnected() }
    }

    fun typed(link: String, key: String) {
        scope.launch { pairing.submit(link, key); startIfConnected() }
    }

    fun pairAgain() {
        pairing.back()
        open(Place.Setup)
    }

    fun disconnect() {
        scope.launch {
            onDisconnected()
            repository.disconnect()
            recorder.clear()
            settingsStore.update { it.copy(dismissed = emptySet()) }
            result.value = null
            pairing.back()
            stack.value = listOf(Place.Setup)
        }
    }

    fun change(update: (AppSettings) -> AppSettings) {
        scope.launch { settingsStore.update(update) }
    }

    private fun startIfConnected() {
        if (pairing.state.value !is PairingState.Connected) return
        result.value = RefreshResult.Ok
        onPaired()
    }
}
