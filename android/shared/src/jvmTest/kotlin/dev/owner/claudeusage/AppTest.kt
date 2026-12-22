package dev.owner.claudeusage

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.owner.claudeusage.data.HistoryStore
import dev.owner.claudeusage.data.Recorder
import dev.owner.claudeusage.data.SettingsStore
import dev.owner.claudeusage.data.UsageApi
import dev.owner.claudeusage.data.UsageRepository
import dev.owner.claudeusage.domain.NotifyKind
import dev.owner.claudeusage.domain.Pairing
import dev.owner.claudeusage.ui.GaugeApp
import dev.owner.claudeusage.ui.GaugeModel
import dev.owner.claudeusage.ui.Place
import dev.owner.claudeusage.ui.components.Tab
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val TWO = """{"schemaVersion":1,"generatedAt":"2026-12-21T09:59:00Z","laptopLastSeen":"2026-12-21T09:58:00Z","accounts":[
{"alias":"alpha","email":"alpha@example.com","plan":"Team","source":"laptop","cloudBackup":"ready","limits":{"sevenDay":{"pct":12}}},
{"alias":"bravo","source":"laptop","cloudBackup":"none","limits":{"sevenDay":{"pct":40}}}]}"""

/** The whole app, driven by taps. */
@OptIn(ExperimentalTestApi::class)
class AppTest {
    private val vault = MemoryVault(Pairing("https://gauge.example.workers.dev", "made-up-key"))
    private val files = List(5) { MemoryStore() }
    private val settings = SettingsStore(files[0])
    private val recorder = Recorder(HistoryStore(files[1]), files[2], files[3], settings)
    private val worker = MockEngine { respond(TWO) }
    private val repository = UsageRepository(
        UsageApi(worker), vault, files[4], isOnline = { true },
        onFresh = { prev, next, now -> recorder.record(prev, next, now) },
    )
    private var scheduled = false
    private val model = GaugeModel(
        repository, recorder, settings, CoroutineScope(Dispatchers.Unconfined), { scheduled = true }, { scheduled = false },
    )

    private fun ComposeUiTest.start() {
        setContent { GaugeApp(model, {}, {}) }
        model.opened()
        waitUntil(timeoutMillis = 5_000) { model.lastResult.value != null || model.places.value.last() == Place.Setup }
        waitForIdle()
    }

    /** The bar floats over the last rows until the page is scrolled to its end. */
    private fun ComposeUiTest.scrollToEnd() {
        repeat(3) { onRoot().performTouchInput { swipeUp() } }
        waitForIdle()
    }

    private val top get() = model.places.value.last()
    private fun canGoBack() = model.canGoBack(model.places.value, model.pairing.state.value)

    @Test
    fun `the three tabs open their screens and back returns to Usage`() = runComposeUiTest {
        start()
        onNodeWithText("Claude usage").assertIsDisplayed()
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
        onNodeWithText("Not set up").performScrollTo().performClick()
        assertEquals(Place.Cloud, top)
        onNodeWithText("usage-widget token add bravo").performScrollTo().assertIsDisplayed()
        model.back()
        assertEquals(Place.Account("bravo"), top)
        waitForIdle()
        onNodeWithContentDescription("Back").performClick()
        assertEquals(Place.Main(Tab.Usage), top)
    }

    @Test
    fun `pulling down far enough refreshes, a small pull does not`() = runComposeUiTest {
        start()
        val before = worker.requestHistory.size
        fun pull(distance: Float) = onRoot().performTouchInput {
            down(topCenter + Offset(0f, 200f))
            repeat(20) { moveBy(Offset(0f, distance.dp.toPx() / 20)) }
            up()
        }
        pull(60f)
        waitForIdle()
        assertEquals(before, worker.requestHistory.size)
        pull(260f)
        waitUntil(timeoutMillis = 5_000) { worker.requestHistory.size == before + 1 }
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
    fun `dragging an account makes it my order`() = runComposeUiTest {
        start()
        model.open(Place.Widgets)
        waitForIdle()
        onNodeWithText("bravo").performTouchInput {
            down(centerRight - Offset(24.dp.toPx(), 0f))
            repeat(20) { moveBy(Offset(0f, -height * 1.4f / 20)) }
            up()
        }
        waitForIdle()
        assertEquals(listOf("bravo", "alpha"), settings.settings.value.widget.order)
        onNodeWithText("My order").performScrollTo().assertIsSelected()
        onNodeWithText("alpha").performScrollTo().assertIsOn().performClick().assertIsOff()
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
        onNodeWithText("Keep it connected").performScrollTo().performClick()
        assertTrue(vault.pairing != null)
        model.open(Place.Disconnect)
        waitForIdle()
        onNodeWithText("Disconnect").performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf<Place>(Place.Setup), model.places.value)
        assertNull(vault.pairing)
        assertNull(model.cached.value)
        assertEquals(listOf("", "", "", ""), listOf(files[1], files[2], files[3], files[4]).map { it.text.orEmpty() })
        assertFalse(scheduled || canGoBack())
    }
}
