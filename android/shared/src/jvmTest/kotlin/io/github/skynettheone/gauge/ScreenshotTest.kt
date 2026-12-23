package io.github.skynettheone.gauge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.skynettheone.gauge.data.AppSettings
import io.github.skynettheone.gauge.data.CachedSnapshot
import io.github.skynettheone.gauge.data.HistoryEntry
import io.github.skynettheone.gauge.data.LogEntry
import io.github.skynettheone.gauge.data.LogKind
import io.github.skynettheone.gauge.data.RefreshResult
import io.github.skynettheone.gauge.data.UpdateState
import io.github.skynettheone.gauge.data.WidgetPrefs
import io.github.skynettheone.gauge.domain.Burn
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.Event
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.NotifyPrefs
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.ui.PhoneState
import io.github.skynettheone.gauge.ui.Toast
import io.github.skynettheone.gauge.ui.about.AboutScreen
import io.github.skynettheone.gauge.ui.about.HelpScreen
import io.github.skynettheone.gauge.ui.about.Licence
import io.github.skynettheone.gauge.ui.about.LicenceScreen
import io.github.skynettheone.gauge.ui.about.LicencesScreen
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
import io.github.skynettheone.gauge.ui.settings.NIGHT
import io.github.skynettheone.gauge.ui.settings.SettingsActions
import io.github.skynettheone.gauge.ui.settings.SettingsScreen
import io.github.skynettheone.gauge.ui.settings.OrderScreen
import io.github.skynettheone.gauge.ui.settings.WidgetScreen
import io.github.skynettheone.gauge.ui.setup.ConnectScreen
import io.github.skynettheone.gauge.ui.setup.ConnectedScreen
import io.github.skynettheone.gauge.ui.setup.ManualScreen
import io.github.skynettheone.gauge.ui.setup.ScanScreen
import io.github.skynettheone.gauge.ui.theme.GaugeTheme
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.usage.DetailScreen
import io.github.skynettheone.gauge.ui.usage.UsageActions
import io.github.skynettheone.gauge.ui.usage.UsageScreen
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** Draws each screen at a common phone width into build/screens, to look at. */
class ScreenshotTest {
    private fun shoot(name: String, height: Int = 915, fontScale: Float = 1f, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(412 * 2, height * 2, Density(2f, fontScale)) {
            // Room for a status bar.
            Box(Modifier.fillMaxSize().background(Palette.background).padding(top = 36.dp)) { GaugeTheme(content) }
        }
        try {
            // Fonts load asynchronously, so let a few frames pass first.
            repeat(20) { scene.render((it * 16).milliseconds.inWholeNanoseconds); Thread.sleep(20) }
            val png = scene.render(1000.milliseconds.inWholeNanoseconds).encodeToData()!!.bytes
            File(System.getProperty("screens"), "$name.png").apply { parentFile.mkdirs() }.writeBytes(png)
        } finally {
            scene.close()
        }
    }

    private fun used(pct: Int) = Limit(pct.toDouble(), NOW + 5.days)

    private val four = snapshot(
        account("alpha", used(23), used(21)),
        account("bravo", used(0), used(72)),
        account("charlie", sevenDay = used(97)),
        account("delta", used(0), used(100)).copy(cloudBackup = CloudBackup.None),
    )

    @Test
    fun connect() = shoot("connect") { ConnectScreen(null, checking = false, {}, {}) }

    @Test
    fun connectError() = shoot("connect-error-large-text", 1000, 1.3f) {
        ConnectScreen("Can't reach that address. Check it and try again.", checking = false, {}, {})
    }

    @Test
    fun manual() = shoot("manual") { ManualScreen(null, false, { _, _ -> }, {}) }

    @Test
    fun manualLargeText() = shoot("manual-large-text", 1150, 1.3f) {
        ManualScreen("The address must start with https://.", false, { _, _ -> }, {})
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manualFilled() = runSkikoComposeUiTest(Size(824f, 1830f), Density(2f)) {
        setContent {
            Box(Modifier.fillMaxSize().background(Palette.background).padding(top = 36.dp)) {
                GaugeTheme { ManualScreen("Can't reach that address. Check it and try again.", false, { _, _ -> }, {}) }
            }
        }
        onNodeWithContentDescription("Key").performTextInput("made-up-key-made-up-key")
        onNodeWithContentDescription("Link").performTextInput("https://claude-usage.a-long-account-name.workers.dev")
        waitForIdle()
        val file = File(System.getProperty("screens"), "manual-filled.png").apply { parentFile.mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }

    @Test
    fun scan() = shoot("scan") {
        // Stands in for the camera's picture.
        ScanScreen({}, {}) { Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF6B5A45), Color(0xFFB9AE9C), Color(0xFF3B4654))))) }
    }

    @Test
    fun scanLargeText() = shoot("scan-large-text", 780, 1.3f) { ScanScreen({}, {}) {} }

    private val weekEnd = NOW + 5.days + 3.hours

    /** Four made-up accounts, with one of each kind of trouble. */
    private val busy = snapshot(
        account("alpha", Limit(23.0, NOW + 3.hours + 29.minutes), Limit(21.0, weekEnd, 27.0, willLastToReset = true), Limit(9.0, weekEnd, 27.0, willLastToReset = true), loginExpiresAt = NOW + 25.days),
        account("bravo", Limit(0.0), Limit(72.0, weekEnd, 18.0, NOW + 11.hours, false), Limit(11.0, weekEnd, 18.0, willLastToReset = true), loginExpiresAt = NOW + 2.days),
        account("charlie", sevenDay = Limit(97.0, NOW + 6.hours, 90.0, willLastToReset = true)),
        account("delta", Limit(0.0), Limit(100.0, NOW + 2.days + 9.hours, 60.0)).copy(cloudBackup = CloudBackup.None),
    ).copy(laptopLastSeen = NOW)

    private val soon = NOW + 2.minutes

    @Test
    fun plans() = shoot("plans", 1300) {
        val all = listOf("Free", "Pro", "Max 20x", "Ultra", "Team", "Enterprise").mapIndexed { i, plan ->
            account("account-$i", used(i * 10), used(i * 12)).copy(plan = plan, email = "account-$i@example.com", loginExpiresAt = NOW + 20.days)
        }
        Usage(CachedSnapshot(snapshot(*all.toTypedArray()), NOW))
    }

    @Composable
    private fun Tabbed(tab: Tab, alert: Boolean = true, content: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
        content()
        BottomBar(Bar.Tabs(tab, alert), {}, {}, Modifier.align(Alignment.BottomCenter))
    }

    @Composable
    private fun Inner(vararg actions: BarAction, toast: Toast? = null, content: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
        content()
        BottomBar(Bar.Actions("page", actions.toList()), {}, {}, Modifier.align(Alignment.BottomCenter)) { ToastLine(toast) {} }
    }

    private val refresh = BarAction(Icons.refresh, "Refresh") {}

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun swipe() = runSkikoComposeUiTest(Size(824f, 1830f), Density(2f)) {
        setContent { Box(Modifier.fillMaxSize().background(Palette.background).padding(top = 36.dp)) { GaugeTheme { Usage(CachedSnapshot(busy, NOW)) } } }
        onNodeWithText("bravo login expires", substring = true).performTouchInput {
            down(centerRight)
            repeat(20) { moveBy(Offset(-9.dp.toPx(), 0f), 30) }
        }
        waitForIdle()
        val file = File(System.getProperty("screens"), "swipe.png").apply { parentFile.mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }

    @Composable
    private fun Usage(cached: CachedSnapshot?, result: RefreshResult? = RefreshResult.Ok, now: Instant = soon, refreshing: Boolean = false) =
        Tabbed(Tab.Usage) { UsageScreen(cached, refreshing, result, UsageActions(), now, TimeZone.UTC) }

    @Test
    fun usage() = shoot("usage") { Usage(CachedSnapshot(busy, NOW)) }

    @Test
    fun usageWhole() = shoot("usage-whole", 1300) { Usage(CachedSnapshot(busy, NOW)) }

    @Test
    fun usageOffline() = shoot("usage-offline", 1400) { Usage(CachedSnapshot(busy, NOW), RefreshResult.Offline, NOW + 7.hours) }

    @Test
    fun usageLargeText() = shoot("usage-large-text", 1700, 1.3f) { Usage(CachedSnapshot(busy, NOW)) }

    @Test
    fun usageLaptopOff() = shoot("usage-laptop-off", 1400) {
        val later = NOW + 3.hours
        val cloud = busy.accounts.map {
            if (it.cloudBackup == CloudBackup.Ready) it.copy(source = Source.Cloud, fetchedAt = later) else it
        }
        Usage(CachedSnapshot(busy.copy(generatedAt = later, accounts = cloud), later), now = later + 1.minutes)
    }

    @Test
    fun usageAllFull() = shoot("usage-all-full") {
        Usage(CachedSnapshot(snapshot(account("alpha", Limit(100.0, NOW + 2.hours), used(30)), account("bravo", used(0), used(100))), NOW))
    }

    @Test
    fun usageKeyRefused() = shoot("usage-key-refused") { Usage(CachedSnapshot(four, NOW), RefreshResult.Unauthorized) }

    @Test
    fun usageNoAccounts() = shoot("usage-no-accounts") { Usage(CachedSnapshot(snapshot(), NOW)) }

    @Test
    fun usageFirstLoad() = shoot("usage-first-load") { Usage(null, null, refreshing = true) }

    private val burn = Burn(
        hours = mapOf("bravo" to listOf(3 to 4.0, 5 to 6.0, 21 to 9.0, 27 to 3.0, 50 to 14.0, 75 to 8.0, 98 to 22.0, 122 to 6.0)
            .associate { (back, pct) -> NOW.epochSeconds / 3600 - back to pct }),
    )

    @Composable
    private fun Detail(alias: String, burn: Burn = this.burn) = DetailScreen(
        busy.accounts.first { it.alias == alias }, "alpha", burn, NotifyPrefs(), {}, {}, soon, TimeZone.UTC,
    )

    @Test
    fun detail() = shoot("detail", 1300) { Inner(refresh) { Detail("bravo") } }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun detailHours() = runSkikoComposeUiTest(Size(824f, 2600f), Density(2f)) {
        setContent { Box(Modifier.fillMaxSize().background(Palette.background).padding(top = 36.dp)) { GaugeTheme { Detail("bravo") } } }
        onNodeWithText("24 hours").performClick()
        onNodeWithContentDescription("Today, 05:00, 6%").performClick()
        waitForIdle()
        val file = File(System.getProperty("screens"), "detail-hours.png").apply { parentFile.mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }

    @Test
    fun detailQuiet() = shoot("detail-quiet", 1000) { Detail("alpha", Burn()) }

    @Test
    fun detailLargeText() = shoot("detail-large-text", 1700, 1.3f) { Detail("bravo") }

    private val past = listOf(
        HistoryEntry(NOW - 13.hours, Event.Past90("charlie", LimitKind.SevenDay, 91.0, null)),
        HistoryEntry(NOW - 15.hours, Event.UsableAgain("alpha", LimitKind.FiveHour, null)),
        HistoryEntry(NOW - 2.days, Event.SourceChanged(Source.Cloud)),
        HistoryEntry(NOW - 3.days, Event.Reset("bravo", LimitKind.FiveHour)),
    )

    @Test
    fun alerts() = shoot("alerts", 1250) { Tabbed(Tab.Alerts) { AlertsScreen(busy, past, {}, {}, soon, TimeZone.UTC) } }

    @Test
    fun alertsQuiet() = shoot("alerts-quiet") { Tabbed(Tab.Alerts, false) { AlertsScreen(snapshot(), emptyList(), {}, {}, soon, TimeZone.UTC) } }

    @Test
    fun settings() = shoot("settings", 1750) {
        Tabbed(Tab.Settings) { SettingsScreen(busy, AppSettings(), {}, SettingsActions(), soon, PhoneState(false, false), 2, "1.0.0") }
    }

    @Test
    fun settingsLargeText() = shoot("settings-large-text", 2000, 1.3f) {
        Tabbed(Tab.Settings) { SettingsScreen(busy, AppSettings(NotifyPrefs(emptySet(), NIGHT)), {}, SettingsActions(), soon) }
    }

    @Test
    fun cloud() = shoot("cloud", 1300) { Inner(refresh) { CloudScreen(busy.accounts, soon) } }

    @Test
    fun about() = shoot("about", 1000) { Tabbed(Tab.Settings) { AboutScreen("1.0.0", {}, {}, UpdateState(checkedAt = soon), now = soon) } }

    @Test
    fun aboutUpdate() = shoot("about-update", 1080) {
        Tabbed(Tab.Settings) { AboutScreen("1.0.0", {}, {}, UpdateState("1.1.0", soon), now = soon) }
    }

    @Test
    fun help() = shoot("help", 1700) { Tabbed(Tab.Settings) { HelpScreen {} } }

    @Test
    fun helpLargeText() = shoot("help-large-text", 2300, 1.3f) { Tabbed(Tab.Settings) { HelpScreen {} } }

    @Test
    fun privacy() = shoot("privacy", 1500) { Tabbed(Tab.Settings) { PrivacyScreen {} } }

    @Test
    fun licences() = shoot("licences", 1100) { Tabbed(Tab.Settings) { LicencesScreen {} } }

    @Test
    fun licence() = shoot("licence") { Tabbed(Tab.Settings) { LicenceScreen(Licence.Inter) } }

    @Test
    fun widget() = shoot("widget", 1750) {
        Inner(
            BarAction(Icons.plus, "Add widget") {},
        ) { WidgetScreen(busy.accounts, WidgetPrefs(hidden = setOf("delta"), opacity = 55), {}, soon, TimeZone.UTC) }
    }

    @Test
    fun order() = shoot("order") { Tabbed(Tab.Settings) { OrderScreen(busy.accounts, WidgetPrefs(ownOrder = true), {}, soon) } }

    @Test
    fun log() = shoot("log") {
        val entries = listOf(
            LogEntry(NOW - 1.minutes, LogKind.Refresh, "Refreshed", "By hand, 4 accounts from the laptop"),
            LogEntry(NOW - 2.minutes, LogKind.Alert, "bravo login expires in 2 days", "Dismissed"),
            LogEntry(NOW - 40.minutes, LogKind.Setting, "Accounts in my order"),
            LogEntry(NOW - 3.hours, LogKind.Notification, "alpha is fresh again"),
            LogEntry(NOW - 14.hours, LogKind.Failure, "No internet", "In the background"),
            LogEntry(NOW - 2.days, LogKind.Connection, "Paired"),
        )
        Inner(BarAction(Icons.trash, "Clear") {}, toast = Toast("Log cleared") {}) { LogScreen(entries, soon, TimeZone.UTC) }
    }

    @Test
    fun disconnect() = shoot("disconnect") { Inner(BarAction(Icons.unlink, "Disconnect", color = Palette.redText) {}) { DisconnectScreen() } }

    @Test
    fun checking() = shoot("connect-checking") { ConnectScreen(null, checking = true, {}, {}) }

    @Test
    fun connected() = shoot("connected") { ConnectedScreen(four, {}, {}, NOW) }

    @Test
    fun connectedLargeText() = shoot("connected-large-text", 1150, 1.3f) {
        val long = account("a-long-account-name", used(10), used(10))
            .copy(email = "a-very-long-address@some-company.example.com", cloudBackup = CloudBackup.TokenInvalid)
        ConnectedScreen(four.copy(accounts = four.accounts + long), {}, {}, NOW)
    }
}
