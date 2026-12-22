package dev.owner.claudeusage.ui

import dev.owner.claudeusage.data.ActivityLog
import dev.owner.claudeusage.data.AppSettings
import dev.owner.claudeusage.data.LogKind
import dev.owner.claudeusage.data.Recorder
import dev.owner.claudeusage.data.RefreshReason
import dev.owner.claudeusage.data.RefreshResult
import dev.owner.claudeusage.data.SettingsStore
import dev.owner.claudeusage.data.UsageRepository
import dev.owner.claudeusage.data.changes
import dev.owner.claudeusage.data.problem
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
    data object Order : Place
    data object Log : Place
    data object Disconnect : Place
}

/** A short message over the bar, with a way back when there is one. */
class Toast(val text: String, val undo: (() -> Unit)? = null)

/**
 * What the app shows, kept outside the activity so turning the phone doesn't lose it.
 * [onPaired] starts the background refresh and [onDisconnected] stops it.
 */
class GaugeModel(
    private val repository: UsageRepository,
    private val recorder: Recorder,
    private val settingsStore: SettingsStore,
    private val activity: ActivityLog,
    private val scope: CoroutineScope,
    private val onPaired: () -> Unit,
    private val onDisconnected: () -> Unit,
) {
    val pairing = PairingFlow(repository)
    val cached = repository.cached
    val records = recorder.records
    val settings = settingsStore.settings
    val log = activity.entries

    // The open screens, the one on top last. Never empty.
    private val stack = MutableStateFlow<List<Place>>(listOf(Place.Loading))
    val places: StateFlow<List<Place>> = stack.asStateFlow()

    private val busy = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = busy.asStateFlow()

    private val result = MutableStateFlow<RefreshResult?>(null)
    val lastResult: StateFlow<RefreshResult?> = result.asStateFlow()

    private val message = MutableStateFlow<Toast?>(null)
    val toast: StateFlow<Toast?> = message.asStateFlow()

    // What a tapped notification or widget is about, until the app has started.
    private var asked: Place? = null

    /** The app came to the front. */
    fun opened() {
        scope.launch {
            if (stack.value.last() == Place.Loading) {
                repository.load()
                settingsStore.load()
                recorder.load()
                activity.load()
                stack.value = listOf(if (repository.isPaired()) Place.Main(Tab.Usage) else Place.Setup)
                asked?.let(::show)
            }
            if (stack.value.first() is Place.Main) {
                onPaired()
                refresh(RefreshReason.Opened)
            }
        }
    }

    /** Opens a page from outside the app. */
    fun show(place: Place) {
        asked = place.takeIf { stack.value.last() == Place.Loading }
        if (stack.value.first() is Place.Main) stack.value = listOf(Place.Main(Tab.Usage), place)
    }

    fun refresh() = refresh(RefreshReason.ByHand)

    private fun refresh(reason: RefreshReason) {
        if (busy.value) return
        busy.value = true
        scope.launch {
            try {
                val answer = repository.refresh()
                result.value = answer
                activity.refreshed(reason, answer, cached.value?.snapshot)
                if (answer == RefreshResult.Ok) forgetFinishedAlerts()
                // Usage shows the outcome itself.
                if (reason == RefreshReason.ByHand && stack.value.last() != Place.Main(Tab.Usage)) say(answer.problem ?: "Up to date")
            } finally {
                busy.value = false
            }
        }
    }

    /** Takes an alert off the Usage screen. It stays on Alerts while it lasts. */
    fun dismiss(id: String, title: String) {
        change { it.copy(dismissed = it.dismissed + id) }
        dismissed(title) { change { it.copy(dismissed = it.dismissed - id) } }
    }

    /** Takes the last refresh's failure off the screen, until another refresh fails. */
    fun dismissProblem() {
        val was = result.value ?: return
        result.value = null
        dismissed(was.problem ?: return) { if (result.value == null) result.value = was }
    }

    private fun dismissed(title: String, restore: () -> Unit) {
        note(LogKind.Alert, title, "Dismissed")
        say("Dismissed") {
            restore()
            note(LogKind.Alert, title, "Put back")
        }
    }

    fun say(text: String, undo: (() -> Unit)? = null) {
        message.value = Toast(text, undo)
    }

    /** [toast] was shown long enough, or its undo was tapped. A newer one stays. */
    fun toastDone(toast: Toast) {
        message.compareAndSet(toast, null)
    }

    private fun note(kind: LogKind, title: String, detail: String = "") {
        scope.launch { activity.add(kind, title, detail) }
    }

    fun clearLog() {
        scope.launch {
            val old = activity.clear()
            say("Log cleared") { scope.launch { activity.restore(old) } }
        }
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
            // It names the accounts too.
            activity.clear()
            activity.add(LogKind.Connection, "Disconnected")
            message.value = null
            result.value = null
            pairing.back()
            stack.value = listOf(Place.Setup)
        }
    }

    fun change(update: (AppSettings) -> AppSettings) {
        scope.launch {
            val old = settings.value
            settingsStore.update(update)
            changes(old, settings.value).forEach { activity.add(LogKind.Setting, it) }
        }
    }

    private fun startIfConnected() {
        if (pairing.state.value !is PairingState.Connected) return
        result.value = RefreshResult.Ok
        note(LogKind.Connection, "Paired")
        onPaired()
    }
}
