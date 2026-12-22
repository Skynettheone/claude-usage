package dev.owner.claudeusage.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.owner.claudeusage.domain.attention
import dev.owner.claudeusage.domain.bestAccount
import dev.owner.claudeusage.ui.alerts.AlertsScreen
import dev.owner.claudeusage.ui.components.NavBar
import dev.owner.claudeusage.ui.components.Tab
import dev.owner.claudeusage.ui.settings.CloudScreen
import dev.owner.claudeusage.ui.settings.DisconnectScreen
import dev.owner.claudeusage.ui.settings.SettingsActions
import dev.owner.claudeusage.ui.settings.SettingsScreen
import dev.owner.claudeusage.ui.settings.WidgetScreen
import dev.owner.claudeusage.ui.setup.ConnectScreen
import dev.owner.claudeusage.ui.setup.ConnectedScreen
import dev.owner.claudeusage.ui.setup.ManualScreen
import dev.owner.claudeusage.ui.setup.PairingState
import dev.owner.claudeusage.ui.setup.ScanScreen
import dev.owner.claudeusage.ui.theme.GaugeTheme
import dev.owner.claudeusage.ui.theme.Motion
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.usage.DetailScreen
import dev.owner.claudeusage.ui.usage.UsageActions
import dev.owner.claudeusage.ui.usage.UsageScreen
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay

/** Every screen. [onScan] asks for the camera first; [viewfinder] shows it and reports a code. */
@Composable
fun GaugeApp(model: GaugeModel, onScan: () -> Unit, viewfinder: @Composable (onCode: (String) -> Unit) -> Unit) = GaugeTheme {
    val places by model.places.collectAsState()
    val cached by model.cached.collectAsState()
    val top = places.last()
    // Keeps "2 min ago" true while a screen is open.
    val now by produceState(Clock.System.now(), cached) {
        while (true) {
            value = Clock.System.now()
            delay(20.seconds)
        }
    }
    // Remembers how far each screen was scrolled while another is on top.
    val saved = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(Palette.background)) {
        AnimatedContent(
            places,
            transitionSpec = {
                val from = initialState.last()
                val to = targetState.last()
                when {
                    from == Place.Loading -> Motion.page(0, opens = false)
                    from is Place.Main && to is Place.Main -> Motion.page(to.tab.compareTo(from.tab), opens = false)
                    else -> Motion.page(if (targetState.size > initialState.size) 1 else -1, opens = true)
                }
            },
            contentKey = { it.last() },
        ) { stack ->
            val place = stack.last()
            saved.SaveableStateProvider(place.toString()) {
                when (place) {
                    Place.Loading -> {}
                    Place.Setup -> Setup(model, stack.size > 1, onScan, viewfinder)
                    else -> Screen(place, model, now)
                }
            }
        }
        // Steps down out of the way while a page is open on top of the tabs.
        AnimatedVisibility(
            top is Place.Main,
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(Motion.glide()) { it / 2 } + fadeIn(tween(160)),
            exit = slideOutVertically(Motion.glide()) { it / 2 } + fadeOut(tween(120)),
        ) {
            val needsYou = remember(cached, now) { cached?.snapshot?.let { attention(it, now).isNotEmpty() } == true }
            val tab = places.filterIsInstance<Place.Main>().lastOrNull()?.tab ?: Tab.Settings
            NavBar(tab, needsYou, model::openTab)
        }
    }
}

@Composable
private fun Screen(place: Place, model: GaugeModel, now: Instant) {
    val cached by model.cached.collectAsState()
    val settings by model.settings.collectAsState()
    val snapshot = cached?.snapshot
    val accounts = snapshot?.accounts.orEmpty()
    val openAccount = { alias: String -> model.open(Place.Account(alias)) }
    val openCloud = { model.open(Place.Cloud) }
    when (place) {
        is Place.Main -> when (place.tab) {
            Tab.Usage -> {
                val refreshing by model.refreshing.collectAsState()
                val result by model.lastResult.collectAsState()
                val actions = remember(model) {
                    UsageActions(
                        model::refresh, model::pairAgain, openAccount, { model.openTab(Tab.Alerts) }, openCloud,
                        model::dismiss, model::dismissProblem,
                    )
                }
                UsageScreen(cached, refreshing, result, actions, now, dismissed = settings.dismissed)
            }
            Tab.Alerts -> {
                val records by model.records.collectAsState()
                AlertsScreen(snapshot, records.events, openAccount, openCloud, now)
            }
            Tab.Settings -> {
                val actions = remember(model) {
                    SettingsActions(openCloud, { model.open(Place.Widgets) }, model::pairAgain, { model.open(Place.Disconnect) })
                }
                SettingsScreen(snapshot, settings, model::change, actions, now)
            }
        }
        is Place.Account -> {
            val records by model.records.collectAsState()
            val account = accounts.find { it.alias == place.alias }
            if (account == null) {
                // It was removed in cswap while it was open.
                LaunchedEffect(place) { model.back() }
            } else {
                val best = bestAccount(accounts, now)?.alias.takeIf { it != account.alias }
                DetailScreen(
                    account, best, records.burn, settings.notify,
                    model::back, openCloud, { model.openTab(Tab.Settings) }, now,
                )
            }
        }
        Place.Cloud -> CloudScreen(accounts, model::back, now)
        Place.Widgets -> WidgetScreen(
            accounts, settings.widget, { change -> model.change { it.copy(widget = change(it.widget)) } }, model::back, now,
        )
        Place.Disconnect -> DisconnectScreen(model::disconnect, model::back)
        Place.Loading, Place.Setup -> {}
    }
}

@Composable
private fun Setup(
    model: GaugeModel,
    alreadyPaired: Boolean,
    onScan: () -> Unit,
    viewfinder: @Composable (onCode: (String) -> Unit) -> Unit,
) {
    val flow = model.pairing
    val state by flow.state.collectAsState()
    val s = state
    val checking = s as? PairingState.Checking
    val step = when {
        s is PairingState.Connected -> Step.Connected
        s is PairingState.Scanning -> Step.Scan
        // One step for typing and checking, so the typed text survives a failed check.
        s is PairingState.Manual || checking?.typed == true -> Step.Manual
        else -> Step.Connect
    }
    AnimatedContent(step, transitionSpec = { Motion.page(targetState.compareTo(initialState).coerceIn(-1, 1), opens = true) }) {
        when (it) {
            Step.Connected -> {
                // Kept for the moment it is still leaving.
                val snapshot = remember { (s as? PairingState.Connected)?.snapshot }
                if (snapshot != null) ConnectedScreen(snapshot, { model.openTab(Tab.Usage) }, onAddWidget = null)
            }
            Step.Scan -> ScanScreen(flow::enterManually, flow::back) { viewfinder(model::scanned) }
            Step.Manual -> ManualScreen((s as? PairingState.Manual)?.error, checking != null, model::typed, flow::back)
            Step.Connect -> ConnectScreen(
                (s as? PairingState.Start)?.error, checking != null, onScan, flow::enterManually,
                onCancel = if (alreadyPaired) model::back else null,
            )
        }
    }
}

/** The screens of pairing, in the order they follow each other. */
private enum class Step { Connect, Scan, Manual, Connected }
