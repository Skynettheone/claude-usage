package dev.owner.claudeusage.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dev.owner.claudeusage.data.RefreshResult
import dev.owner.claudeusage.data.UsageRepository
import dev.owner.claudeusage.ui.setup.ConnectScreen
import dev.owner.claudeusage.ui.setup.ConnectedScreen
import dev.owner.claudeusage.ui.setup.ManualScreen
import dev.owner.claudeusage.ui.setup.PairingFlow
import dev.owner.claudeusage.ui.setup.PairingState
import dev.owner.claudeusage.ui.setup.ScanScreen
import dev.owner.claudeusage.ui.theme.GaugeTheme
import dev.owner.claudeusage.ui.usage.UsageScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** What the app shows, kept outside the activity so turning the phone doesn't lose it. [onPaired] starts the background refresh. */
class GaugeModel(
    private val repository: UsageRepository,
    private val scope: CoroutineScope,
    private val onPaired: () -> Unit,
) {
    enum class Place { Loading, Setup, Usage }

    val pairing = PairingFlow(repository)
    val cached = repository.cached

    private val currentPlace = MutableStateFlow(Place.Loading)
    val place: StateFlow<Place> = currentPlace.asStateFlow()

    private val busy = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = busy.asStateFlow()

    private val result = MutableStateFlow<RefreshResult?>(null)
    val lastResult: StateFlow<RefreshResult?> = result.asStateFlow()

    /** The app came to the front. */
    fun opened() {
        scope.launch {
            if (currentPlace.value == Place.Loading) {
                repository.load()
                currentPlace.value = if (repository.isPaired()) Place.Usage else Place.Setup
            }
            if (currentPlace.value == Place.Usage) {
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
            } finally {
                busy.value = false
            }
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
        currentPlace.value = Place.Setup
    }

    fun openUsage() {
        result.value = RefreshResult.Ok
        currentPlace.value = Place.Usage
    }

    private fun startIfConnected() {
        if (pairing.state.value is PairingState.Connected) onPaired()
    }
}

/** Every screen. [onScan] asks for the camera first; [viewfinder] shows it and reports a code. */
@Composable
fun GaugeApp(model: GaugeModel, onScan: () -> Unit, viewfinder: @Composable (onCode: (String) -> Unit) -> Unit) = GaugeTheme {
    val place by model.place.collectAsState()
    when (place) {
        GaugeModel.Place.Loading -> {}
        GaugeModel.Place.Setup -> Setup(model, onScan, viewfinder)
        GaugeModel.Place.Usage -> {
            val cached by model.cached.collectAsState()
            val refreshing by model.refreshing.collectAsState()
            val result by model.lastResult.collectAsState()
            // Keeps "2 min ago" true while the screen is open.
            val now by produceState(Clock.System.now(), cached) {
                while (true) {
                    value = Clock.System.now()
                    delay(20.seconds)
                }
            }
            UsageScreen(cached, refreshing, result, model::refresh, model::pairAgain, now)
        }
    }
}

@Composable
private fun Setup(model: GaugeModel, onScan: () -> Unit, viewfinder: @Composable (onCode: (String) -> Unit) -> Unit) {
    val flow = model.pairing
    val state by flow.state.collectAsState()
    val s = state
    val checking = s as? PairingState.Checking
    when {
        s is PairingState.Connected -> ConnectedScreen(s.snapshot, model::openUsage, onAddWidget = null)
        s is PairingState.Scanning -> ScanScreen(flow::enterManually, flow::back) { viewfinder(model::scanned) }
        // One branch for typing and checking, so the typed text survives a failed check.
        s is PairingState.Manual || checking?.typed == true ->
            ManualScreen((s as? PairingState.Manual)?.error, checking != null, model::typed, flow::back)
        else -> ConnectScreen((s as? PairingState.Start)?.error, checking != null, onScan, flow::enterManually)
    }
}
