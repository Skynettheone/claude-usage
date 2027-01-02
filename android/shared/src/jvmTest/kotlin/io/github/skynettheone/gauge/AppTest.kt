package io.github.skynettheone.gauge

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.skynettheone.gauge.data.ActivityLog
import io.github.skynettheone.gauge.data.HistoryStore
import io.github.skynettheone.gauge.data.Recorder
import io.github.skynettheone.gauge.data.SettingsStore
import io.github.skynettheone.gauge.data.Updates
import io.github.skynettheone.gauge.data.UsageApi
import io.github.skynettheone.gauge.data.UsageRepository
import io.github.skynettheone.gauge.data.WidgetPrefs
import io.github.skynettheone.gauge.domain.NotifyKind
import io.github.skynettheone.gauge.domain.Pairing
import io.github.skynettheone.gauge.ui.GaugeApp
import io.github.skynettheone.gauge.ui.GaugeModel
import io.github.skynettheone.gauge.ui.Phone
import io.github.skynettheone.gauge.ui.Place
import io.github.skynettheone.gauge.ui.about.Licence
import io.github.skynettheone.gauge.ui.about.Links
import io.github.skynettheone.gauge.ui.components.Tab
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

private const val TWO = """{"schemaVersion":1,"generatedAt":"2026-12-21T09:59:00Z","laptopLastSeen":"2026-12-21T09:58:00Z","accounts":[
{"alias":"alpha","email":"alpha@example.com","plan":"Team","source":"laptop","cloudBackup":"ready","limits":{"sevenDay":{"pct":12}}},
{"alias":"bravo","source":"laptop","cloudBackup":"none","limits":{"sevenDay":{"pct":40}}}]}"""

/** Both accounts need a new backup token. */
private val REFUSED = TWO.replace("\"ready\"", "\"token invalid\"").replace("\"none\"", "\"token invalid\"")

/** The whole app, driven by taps. */
@OptIn(ExperimentalTestApi::class)
class AppTest {
    private val vault = MemoryVault(Pairing("https://gauge.example.workers.dev", "made-up-key"))
    private val files = List(7) { MemoryStore() }
    private val settings = SettingsStore(files[0])
    private val recorder = Recorder(HistoryStore(files[1]), files[2], files[3], settings)
    private val log = ActivityLog(files[5])
    private var answer = TWO
    private var asked = ""
    private val worker = MockEngine { respond(if (it.url.encodedPath == "/refresh") asked else answer) }
    private val fetches get() = worker.requestHistory.count { it.url.encodedPath == "/usage" }
    private val repository = UsageRepository(
        UsageApi(worker), vault, files[4], isOnline = { true }, lookEvery = 20.milliseconds,
        onFresh = { prev, next, now -> recorder.record(prev, next, now) },
    )
    private var newest = "1.2.3"
    private val github = MockEngine { respond(release(newest)) }
    private var scheduled = false
    private var restarts = 0
    private val model = GaugeModel(
        repository, recorder, settings, log, Updates(github, files[6], "1.2.3"), CoroutineScope(Dispatchers.Unconfined),
        onPaired = { scheduled = true }, onRefreshed = { restarts++ }, onDisconnected = { scheduled = false },
    )

    private fun ComposeUiTest.start() {
        setContent { GaugeApp(model, Phone()) }
        model.opened()
        waitUntil(timeoutMillis = 5_000) { model.lastResult.value != null || model.places.value.last() == Place.Setup }
        waitForIdle()
    }

    /** The bar floats over the last rows until the page is scrolled to its end. */
    private fun ComposeUiTest.scrollToEnd() {
        repeat(5) { onRoot().performTouchInput { swipeUp() } }
        waitForIdle()
    }

    private val top get() = model.places.value.last()
    private fun canGoBack() = model.canGoBack(model.places.value, model.pairing.state.value)

    @Test
    fun `the three tabs open their screens and back returns to Usage`() = runComposeUiTest {
        start()
        onNodeWithText("Claude Usage").assertIsDisplayed()
        assertFalse(canGoBack())
        onNodeWithText("Alerts").performClick()
        onNodeWithText("Nothing needs you").assertIsDisplayed()
        onAllNodesWithText("Settings").onFirst().performClick()
        onNodeWithText("Notify me when").assertIsDisplayed()
        assertTrue(canGoBack())
        model.back()
        waitForIdle()
        assertEquals(Place.Main(Tab.Usage), top)
    }

    @Test
    fun `an account opens, leads to cloud backup, and backs out the same way`() = runComposeUiTest {
        start()
        onNodeWithText("40%").performScrollTo().performClick()
        assertEquals(Place.Account("bravo"), top)
        onNodeWithText("Off").performScrollTo().performClick()
        assertEquals(Place.Cloud, top)
        onNodeWithText("usage-widget token add bravo").performScrollTo().assertIsDisplayed()
        model.back()
        assertEquals(Place.Account("bravo"), top)
        waitForIdle()
        onNodeWithContentDescription("Back").performClick()
        assertEquals(Place.Main(Tab.Usage), top)
    }

    @Test
    fun `settings lead to help, privacy, about and the licences`() = runComposeUiTest {
        var link = ""
        setContent { GaugeApp(model, Phone(version = "1.2.3", browse = { link = it })) }
        model.opened()
        waitUntil(timeoutMillis = 5_000) { model.lastResult.value != null }
        model.openTab(Tab.Settings)
        waitForIdle()
        scrollToEnd()
        onNodeWithText("1.2.3").assertIsDisplayed()
        onNodeWithText("Help").performClick()
        assertEquals(Place.Help, top)
        model.back()
        waitForIdle()
        onNodeWithText("Privacy").performClick()
        assertEquals(Place.Privacy, top)
        waitForIdle()
        scrollToEnd()
        onNodeWithText("Full privacy policy").performClick()
        assertEquals(Links.PRIVACY, link)
        model.back()
        waitForIdle()
        onNodeWithText("About this app").performClick()
        waitForIdle()
        onNodeWithText("Skynettheone").performClick()
        assertEquals(Links.DEVELOPER, link)
        scrollToEnd()
        onNodeWithText("Open-source licences").performClick()
        assertEquals(Place.Licences, top)
        waitForIdle()
        onNodeWithText(Licence.App.title).performClick()
        assertEquals(Place.LicenceText(Licence.App), top)
    }

    @Test
    fun `a new version shows in settings and downloads from about`() = runComposeUiTest {
        var link = ""
        newest = "1.3.0"
        setContent { GaugeApp(model, Phone(version = "1.2.3", browse = { link = it })) }
        model.opened()
        waitUntil(timeoutMillis = 5_000) { model.updates.value.available != null }
        model.openTab(Tab.Settings)
        waitForIdle()
        scrollToEnd()
        onNodeWithText("1.3.0 available").performClick()
        waitForIdle()
        onNodeWithText("Update to 1.3.0").performScrollTo().performClick()
        assertEquals(Links.SOURCE + "/releases/download/v1.3.0/claude-usage-1.3.0.apk", link)
        assertEquals(1, github.requestHistory.size)
        scrollToEnd()
        onNodeWithText("Check for updates").performClick()
        waitUntil(timeoutMillis = 5_000) { github.requestHistory.size == 2 && !model.updates.value.checking }
        onNodeWithText("Check every day").performClick()
        waitForIdle()
        assertFalse(settings.settings.value.checkUpdates)
    }

    @Test
    fun `a page moves in over the old one, and tapping back halfway is safe`() = runComposeUiTest {
        start()
        mainClock.autoAdvance = false
        onNodeWithText("40%").performScrollTo()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("40%").performClick()
        mainClock.advanceTimeBy(80)
        // Both are on their way, one out and one in.
        onNodeWithText("Claude Usage").assertExists()
        onNodeWithText("Limits").assertExists()
        model.back()
        mainClock.advanceTimeBy(2_000)
        onNodeWithText("Claude Usage").assertIsDisplayed()
        onNodeWithText("Limits").assertDoesNotExist()
        onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun `refresh is level with the title and the line under it`() = runComposeUiTest {
        start()
        val title = onNodeWithText("Claude Usage").getBoundsInRoot()
        val age = onNodeWithText("From laptop", substring = true).getBoundsInRoot()
        val refresh = onNodeWithContentDescription("Refresh").getBoundsInRoot()
        assertEquals(((title.top + age.bottom) / 2).value, ((refresh.top + refresh.bottom) / 2).value, 1f)
    }

    @Test
    fun `an alert swiped off Usage stays on Alerts and shows again the next time it happens`() = runComposeUiTest {
        answer = REFUSED
        start()
        val alpha = "alpha needs a new backup token"
        val bravo = "bravo needs a new backup token"
        onNodeWithText("1 more in Alerts").assertIsDisplayed()
        onNodeWithText(alpha).performTouchInput { swipeLeft() }
        waitForIdle()
        onNodeWithText(alpha).assertDoesNotExist()
        // Taken back, then swiped away again.
        onNodeWithText("Undo").performClick()
        waitForIdle()
        onNodeWithText(alpha).assertIsDisplayed().performTouchInput { swipeLeft() }
        waitForIdle()
        // To the right does nothing, and a small nudge to the left only shows what a longer one would do.
        onNodeWithText(bravo).performTouchInput { swipeRight() }
        waitForIdle()
        onNodeWithText("Dismiss").assertDoesNotExist()
        onNodeWithText(bravo).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-6.dp.toPx(), 0f), 60) }
        }
        onNodeWithText("Dismiss").assertExists()
        onNodeWithText(bravo).performTouchInput { up() }
        waitForIdle()
        onNodeWithText("Dismiss").assertDoesNotExist()
        onNodeWithText(bravo).assertIsDisplayed().performTouchInput { swipeLeft() }
        waitForIdle()
        onNodeWithText(bravo).assertDoesNotExist()
        assertEquals(setOf("token alpha", "token bravo"), settings.settings.value.dismissed)
        assertTrue(files[0].text!!.contains("token alpha"))

        model.openTab(Tab.Alerts)
        waitForIdle()
        onNodeWithText(alpha).assertExists()
        onNodeWithText(bravo).assertExists()

        model.openTab(Tab.Usage)
        fun refreshed(body: String) {
            val before = fetches
            answer = body
            model.refresh()
            waitUntil(timeoutMillis = 5_000) { fetches == before + 1 && !model.refreshing.value }
            waitForIdle()
        }
        refreshed(REFUSED)
        onNodeWithText(alpha).assertDoesNotExist()
        refreshed(TWO)
        assertEquals(emptySet(), settings.settings.value.dismissed)
        refreshed(REFUSED)
        onNodeWithText(alpha).assertIsDisplayed()
    }

    @Test
    fun `a refresh that works starts the 15 minutes again, a failed one does not`() = runComposeUiTest {
        start()
        val opened = restarts
        fun press() {
            val before = fetches
            model.refresh()
            waitUntil(timeoutMillis = 5_000) { fetches == before + 1 && !model.refreshing.value }
        }
        press()
        assertEquals(opened + 1, restarts)
        answer = "not usage"
        press()
        assertEquals(opened + 1, restarts)
    }

    @Test
    fun `refresh waits for the laptop and then drops an account it no longer has`() = runComposeUiTest {
        start()
        onAllNodesWithText("bravo").onFirst().assertExists()
        asked = """{"askedAt":"2026-12-21T09:59:30Z"}"""
        model.refresh()
        assertTrue(model.refreshing.value)
        answer = """{"schemaVersion":1,"generatedAt":"2026-12-21T10:00:20Z","laptopLastSeen":"2026-12-21T10:00:10Z","accounts":[
            {"alias":"alpha","source":"laptop","cloudBackup":"ready","limits":{"sevenDay":{"pct":12}}}]}"""
        waitUntil(timeoutMillis = 5_000) { !model.refreshing.value }
        waitForIdle()
        assertEquals(0, onAllNodesWithText("bravo").fetchSemanticsNodes().size)
        assertNull(model.toast.value)
    }

    @Test
    fun `a laptop that does not answer is said so`() = runComposeUiTest {
        start()
        asked = """{"askedAt":"2026-12-21T09:59:30Z"}"""
        model.refresh()
        waitUntil(timeoutMillis = 5_000) { !model.refreshing.value }
        assertEquals("Your laptop didn't answer", model.toast.value?.text)
    }

    @Test
    fun `pulling down far enough refreshes, a small pull does not`() = runComposeUiTest {
        start()
        val before = fetches
        fun pull(distance: Float) = onRoot().performTouchInput {
            down(topCenter + Offset(0f, 200f))
            repeat(20) { moveBy(Offset(0f, distance.dp.toPx() / 20)) }
            up()
        }
        pull(60f)
        waitForIdle()
        assertEquals(before, fetches)
        pull(260f)
        waitUntil(timeoutMillis = 5_000) { fetches == before + 1 }
    }

    @Test
    fun `switches are saved`() = runComposeUiTest {
        start()
        model.openTab(Tab.Settings)
        waitForIdle()
        onNodeWithText("Past 90%").performScrollTo().assertIsOn().performClick().assertIsOff()
        onNodeWithText("Quiet hours").performScrollTo().assertIsOff().performClick().assertIsOn()
        scrollToEnd()
        onNodeWithText("% left").performClick()
        waitForIdle()
        val saved = settings.settings.value
        assertEquals(NotifyKind.entries.toSet() - NotifyKind.Past90, saved.notify.enabled)
        assertTrue(saved.notify.quiet != null && saved.widget.showUsed)
        assertTrue(files[0].text!!.contains("showUsed"))
    }

    @Test
    fun `the bar stays on every page and holds the main action of that page`() = runComposeUiTest {
        start()
        fun has(vararg labels: String) {
            waitForIdle()
            onNodeWithContentDescription("Back").assertIsDisplayed()
            labels.forEach { onNodeWithText(it).assertIsDisplayed() }
            onNodeWithText("Alerts").assertDoesNotExist()
        }
        model.open(Place.Account("alpha"))
        has("Refresh")
        model.open(Place.Cloud)
        has("Refresh")
        model.open(Place.Log)
        has("Clear")
        model.open(Place.Disconnect)
        has("Disconnect")
        model.openTab(Tab.Alerts)
        waitForIdle()
        onNodeWithContentDescription("Back").assertDoesNotExist()
        onNodeWithText("Usage").assertIsDisplayed()
    }

    @Test
    fun `a page without an action keeps the tabs, and its own tab leads back`() = runComposeUiTest {
        start()
        model.openTab(Tab.Settings)
        model.open(Place.Order)
        waitForIdle()
        listOf("Usage", "Alerts").forEach { onNodeWithText(it).assertIsDisplayed() }
        onNodeWithContentDescription("Back").assertDoesNotExist()
        onNodeWithText("Settings").assertIsSelected().performClick()
        assertEquals(Place.Main(Tab.Settings), top)
    }

    @Test
    fun `the lit pill goes to a tab while the finger is still on it`() = runComposeUiTest {
        start()
        onNodeWithText("Settings").performTouchInput { down(center) }
        waitForIdle()
        assertEquals(Place.Main(Tab.Usage), top)
        onNodeWithText("Settings").performTouchInput { up() }
        assertEquals(Place.Main(Tab.Settings), top)
    }

    @Test
    fun `my order and the number style change the Usage screen`() = runComposeUiTest {
        start()
        fun ComposeUiTest.firstIs(first: String, second: String) {
            model.openTab(Tab.Usage)
            waitForIdle()
            val tops = listOf(first, second).map { onAllNodesWithText(it, useUnmergedTree = true).onLast().getBoundsInRoot().top }
            assertTrue(tops[0] < tops[1], "$first should be above $second")
        }
        firstIs("alpha", "bravo")
        onNodeWithText("60% left", useUnmergedTree = true).assertExists()
        model.change { it.copy(widget = WidgetPrefs(order = listOf("bravo", "alpha"), ownOrder = true, showUsed = true)) }
        firstIs("bravo", "alpha")
        onNodeWithText("40% used", useUnmergedTree = true).assertExists()
        onNodeWithText("My order").performScrollTo().performClick()
        assertEquals(Place.Order, top)
    }

    @Test
    fun `the activity log lists what happened and can be cleared`() = runComposeUiTest {
        answer = REFUSED
        start()
        onNodeWithText("alpha needs a new backup token").performTouchInput { swipeLeft() }
        waitForIdle()
        model.change { it.copy(notify = it.notify.copy(enabled = NotifyKind.entries.toSet() - NotifyKind.Past90)) }
        model.openTab(Tab.Settings)
        waitForIdle()
        onNodeWithText("Activity log").performScrollTo()
        scrollToEnd()
        onNodeWithText("Activity log").performClick()
        waitForIdle()
        assertEquals(Place.Log, top)
        onNodeWithText("alpha needs a new backup token", substring = true).assertExists()
        onNodeWithText("Past 90% notifications off").assertExists()
        onNodeWithText("App opened, 2 accounts from the laptop").assertExists()
        listOf("gauge.example", "made-up-key").forEach { assertFalse(it in files[5].text!!, "$it is in the log") }
        onNodeWithText("Clear").performClick()
        waitForIdle()
        onNodeWithText("Nothing yet").assertExists()
        onNodeWithText("Undo").performClick()
        waitForIdle()
        onNodeWithText("Past 90% notifications off").assertExists()
    }

    @Test
    fun `dragging an account makes it my order`() = runComposeUiTest {
        start()
        model.open(Place.Order)
        waitForIdle()
        onNodeWithText("bravo").performTouchInput {
            down(centerRight - Offset(24.dp.toPx(), 0f))
            repeat(20) { moveBy(Offset(0f, -height * 1.4f / 20)) }
            up()
        }
        waitForIdle()
        assertEquals(listOf("bravo", "alpha"), settings.settings.value.widget.order)
        // It stays where it was dropped once it has settled.
        assertTrue(onNodeWithText("bravo").getBoundsInRoot().top < onNodeWithText("alpha").getBoundsInRoot().top)
        onNodeWithText("My order").performScrollTo().assertIsSelected()
    }

    @Test
    fun `the widget leaves out an account that is switched off`() = runComposeUiTest {
        start()
        model.open(Place.Widgets)
        waitForIdle()
        scrollToEnd()
        onNodeWithText("alpha").assertIsOn().performClick().assertIsOff()
        assertEquals(setOf("alpha"), settings.settings.value.widget.hidden)
    }

    @Test
    fun `pairing again can be cancelled`() = runComposeUiTest {
        start()
        model.openTab(Tab.Settings)
        waitForIdle()
        scrollToEnd()
        onNodeWithText("Pair again").performClick()
        onNodeWithText("Keep the current pairing").performScrollTo().performClick()
        assertEquals(Place.Main(Tab.Settings), top)
        assertTrue(vault.pairing != null)
    }

    @Test
    fun `disconnecting asks first, then forgets everything but the settings`() = runComposeUiTest {
        start()
        assertTrue(scheduled)
        model.openTab(Tab.Settings)
        waitForIdle()
        scrollToEnd()
        onNodeWithText("Disconnect this phone").performClick()
        waitForIdle()
        onNodeWithContentDescription("Back").performClick()
        assertTrue(vault.pairing != null)
        model.change { it.copy(widget = WidgetPrefs(hidden = setOf("bravo"), order = listOf("charlie"), ownOrder = true, opacity = 40)) }
        waitForIdle()
        model.open(Place.Disconnect)
        waitForIdle()
        onNodeWithText("Disconnect").performClick()
        waitForIdle()
        assertEquals(listOf<Place>(Place.Setup), model.places.value)
        assertNull(vault.pairing)
        assertNull(model.cached.value)
        assertEquals(listOf("", "", "", ""), listOf(files[1], files[2], files[3], files[4]).map { it.text.orEmpty() })
        assertEquals(WidgetPrefs(opacity = 40), model.settings.value.widget)
        assertFalse(scheduled || canGoBack())
    }
}
