package io.github.skynettheone.gauge.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.skynettheone.gauge.data.LogKind
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.attention
import io.github.skynettheone.gauge.domain.bestAccount
import io.github.skynettheone.gauge.ui.about.AboutScreen
import io.github.skynettheone.gauge.ui.about.HelpScreen
import io.github.skynettheone.gauge.ui.about.LicenceScreen
import io.github.skynettheone.gauge.ui.about.LicencesScreen
import io.github.skynettheone.gauge.ui.about.Links
import io.github.skynettheone.gauge.ui.about.PrivacyScreen
import io.github.skynettheone.gauge.ui.alerts.AlertsScreen
import io.github.skynettheone.gauge.ui.components.Bar
import io.github.skynettheone.gauge.ui.components.BarAction
import io.github.skynettheone.gauge.ui.components.BottomBar
import io.github.skynettheone.gauge.ui.components.Tab
import io.github.skynettheone.gauge.ui.components.ToastLine
import io.github.skynettheone.gauge.ui.log.LogScreen
import io.github.skynettheone.gauge.ui.settings.CloudScreen
import io.github.skynettheone.gauge.ui.settings.DisconnectScreen
import io.github.skynettheone.gauge.ui.settings.OrderScreen
import io.github.skynettheone.gauge.ui.settings.SettingsActions
import io.github.skynettheone.gauge.ui.settings.SettingsScreen
import io.github.skynettheone.gauge.ui.settings.WidgetScreen
import io.github.skynettheone.gauge.ui.setup.ConnectScreen
import io.github.skynettheone.gauge.ui.setup.ConnectedScreen
import io.github.skynettheone.gauge.ui.setup.ManualScreen
import io.github.skynettheone.gauge.ui.setup.PairingState
import io.github.skynettheone.gauge.ui.setup.ScanScreen
import io.github.skynettheone.gauge.ui.theme.GaugeTheme
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Motion
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.usage.DetailScreen
import io.github.skynettheone.gauge.ui.usage.UsageActions
import io.github.skynettheone.gauge.ui.usage.UsageScreen
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay

/** Every screen, over the one bar they share. */
@Composable
fun GaugeApp(model: GaugeModel, phone: Phone) = GaugeTheme {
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
                    // The first screen is simply there.
                    from == Place.Loading -> EnterTransition.None togetherWith ExitTransition.None
                    from is Place.Main && to is Place.Main -> Motion.page(to.tab.compareTo(from.tab), opens = false)
                    else -> Motion.page(if (targetState.size >= initialState.size) 1 else -1, opens = true)
                }
            },
            contentKey = { it.last() },
        ) { stack ->
            val place = stack.last()
            saved.SaveableStateProvider(place.toString()) {
                when (place) {
                    Place.Loading -> {}
                    Place.Setup -> Setup(model, stack.size > 1, phone)
                    else -> Screen(place, model, phone, now)
                }
            }
        }
        if (top != Place.Loading && top != Place.Setup) {
            val toast by model.toast.collectAsState()
            BottomBar(rememberBar(places, model, phone, now), model::openTab, model::back, Modifier.align(Alignment.BottomCenter)) {
                ToastLine(toast, model::toastDone)
            }
        }
    }
}

/** The one thing the open page is for doing. A page without one keeps the tabs, with the one it was opened from lit. */
@Composable
private fun rememberBar(places: List<Place>, model: GaugeModel, phone: Phone, now: Instant): Bar {
    val cached by model.cached.collectAsState()
    val refreshing by model.refreshing.collectAsState()
    val log by model.log.collectAsState()
    val snapshot = cached?.snapshot
    val place = places.last()
    val refresh = BarAction(Icons.refresh, "Refresh", turning = refreshing, onClick = model::refresh)
    val action = when (place) {
        is Place.Account, Place.Cloud -> refresh
        Place.Widgets -> phone.addWidget?.let { BarAction(Icons.plus, "Add widget", onClick = it) }
        Place.Log -> BarAction(Icons.trash, "Clear", log.isNotEmpty(), onClick = model::clearLog)
        Place.Disconnect -> BarAction(Icons.unlink, "Disconnect", color = Palette.redText, onClick = model::disconnect)
        is Place.Main, Place.Order, Place.About, Place.Help, Place.Privacy, Place.Licences, is Place.LicenceText, Place.Loading, Place.Setup -> null
    }
    val needsYou = remember(cached, now) { snapshot?.let { attention(it, now).isNotEmpty() } == true }
    if (action != null) return Bar.Actions(place.toString(), listOf(action))
    return Bar.Tabs((places.first() as? Place.Main)?.tab ?: Tab.Usage, needsYou)
}

@Composable
private fun Screen(place: Place, model: GaugeModel, phone: Phone, now: Instant) {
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
                        { model.open(Place.Order) }, model::dismiss, model::dismissProblem,
                    )
                }
                UsageScreen(cached, refreshing, result, actions, now, settings = settings)
            }
            Tab.Alerts -> {
                val records by model.records.collectAsState()
                AlertsScreen(snapshot, records.events, openAccount, openCloud, now)
            }
            Tab.Settings -> {
                val log by model.log.collectAsState()
                val updates by model.updates.collectAsState()
                val actions = remember(model, phone) {
                    SettingsActions(
                        openCloud, { model.open(Place.Widgets) }, { model.open(Place.Order) }, model::pairAgain, { model.open(Place.Disconnect) },
                        { model.open(Place.Log) }, phone.allowNotifications, phone.allowBackground, phone.testNotification,
                        { model.open(Place.Help) }, { model.open(Place.Privacy) }, { model.open(Place.About) },
                    )
                }
                SettingsScreen(snapshot, settings, model::change, actions, now, phone.state(), log.count { it.kind == LogKind.Failure }, phone.version, updates.available)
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
                DetailScreen(account, best, records.burn, settings.notify, openCloud, { model.openTab(Tab.Settings) }, now)
            }
        }
        Place.Cloud -> CloudScreen(accounts, now)
        Place.Widgets -> WidgetScreen(accounts, settings.widget, { change -> model.change { it.copy(widget = change(it.widget)) } }, now)
        Place.Order -> OrderScreen(accounts, settings.widget, { change -> model.change { it.copy(widget = change(it.widget)) } }, now)
        Place.Log -> {
            val log by model.log.collectAsState()
            LogScreen(log, now)
        }
        Place.Disconnect -> DisconnectScreen()
        Place.About -> {
            val updates by model.updates.collectAsState()
            AboutScreen(
                phone.version, { model.open(Place.Licences) }, phone.browse, updates, settings.checkUpdates,
                model::checkForUpdate, { on -> model.change { it.copy(checkUpdates = on) } }, now,
            )
        }
        Place.Help -> HelpScreen(phone.browse)
        Place.Privacy -> PrivacyScreen(phone.browse)
        Place.Licences -> LicencesScreen { model.open(Place.LicenceText(it)) }
        is Place.LicenceText -> LicenceScreen(place.licence)
        Place.Loading, Place.Setup -> {}
    }
}

@Composable
private fun Setup(model: GaugeModel, alreadyPaired: Boolean, phone: Phone) {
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
                if (snapshot != null) ConnectedScreen(snapshot, { model.openTab(Tab.Usage) }, phone.addWidget)
            }
            Step.Scan -> ScanScreen(flow::enterManually, flow::back) { torch -> phone.viewfinder(torch, model::scanned) }
            Step.Manual -> ManualScreen((s as? PairingState.Manual)?.error, checking != null, model::typed, flow::back)
            Step.Connect -> ConnectScreen(
                (s as? PairingState.Start)?.error, checking != null, phone.scan, flow::enterManually, { phone.browse(Links.GUIDE) },
                onCancel = if (alreadyPaired) model::back else null,
            )
        }
    }
}

/** The screens of pairing, in the order they follow each other. */
private enum class Step { Connect, Scan, Manual, Connected }
