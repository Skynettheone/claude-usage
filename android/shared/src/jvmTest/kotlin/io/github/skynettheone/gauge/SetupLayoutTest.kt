package io.github.skynettheone.gauge

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.skynettheone.gauge.ui.setup.ConnectScreen
import io.github.skynettheone.gauge.ui.setup.ConnectedScreen
import io.github.skynettheone.gauge.ui.setup.ManualScreen
import io.github.skynettheone.gauge.ui.theme.GaugeTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The spacing rules every setup screen follows, measured rather than judged by eye. */
@OptIn(ExperimentalTestApi::class)
class SetupLayoutTest {
    private fun ComposeUiTest.bounds(text: String) = onNodeWithText(text, substring = true).getUnclippedBoundsInRoot()

    /** [beside] is the width of an icon and its gap, which are centred together with the text. */
    private fun ComposeUiTest.assertCentred(text: String, within: DpRect, beside: Dp = 0.dp) {
        val box = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val off = abs(((box.left - beside + box.right) / 2 - (within.left + within.right) / 2).value)
        assertTrue(off <= 1f, "$text is $off dp off centre")
    }

    private fun ComposeUiTest.assertSameButtons(first: String, second: String, beside: Dp = 0.dp) {
        val a = bounds(first)
        val b = bounds(second)
        assertEquals(a.height, b.height, "button heights")
        assertEquals(a.width, b.width, "button widths")
        assertEquals(10.dp, b.top - a.bottom, "gap between buttons")
        assertCentred(first, a, beside)
        assertCentred(second, b)
    }

    @Test
    fun `rows share one text edge and spacing keeps them apart`() = runComposeUiTest {
        setContent { GaugeTheme { ConnectScreen(null, checking = false, {}, {}) } }
        val lines = listOf(
            "On the laptop, run", "usage-widget pair", "Scan the code it shows", "It carries your private link and key",
        ).map { bounds(it) }
        // The command's background, not its letters, is what lines up.
        val edges = lines.mapIndexed { i, it -> if (i == 1) it.left - 7.dp else it.left }
        assertEquals(1, edges.distinct().size, "text edges $edges")
        val within = lines[1].top - 3.dp - lines[0].bottom
        val between = lines[2].top - lines[1].bottom - 3.dp
        assertTrue(between >= within * 5, "rows are $between apart, lines $within")
    }

    @Test
    fun `status lines are centred over matching buttons`() = runComposeUiTest {
        setContent { GaugeTheme { ConnectScreen("No answer.", checking = false, {}, {}) } }
        assertSameButtons("Scan code", "Enter link and key instead", beside = 26.dp)
        assertCentred("No answer.", bounds("Scan code"))
        assertEquals(16.dp, bounds("Scan code").top - bounds("Your Claude logins never leave the laptop.").bottom)
    }

    @Test
    fun `the typed screen follows the same rules`() = runComposeUiTest {
        setContent { GaugeTheme { ManualScreen("No answer.", false, { _, _ -> }, {}) } }
        assertSameButtons("Connect", "Scan the code instead")
        assertCentred("No answer.", bounds("Connect"))
        listOf("Link" to "usage-widget status", "Key" to "usage-widget secret phone").forEach { (name, command) ->
            val title = onNodeWithText(name).getUnclippedBoundsInRoot()
            val box = onNodeWithContentDescription(name).getUnclippedBoundsInRoot()
            assertEquals(title.left, box.left, "the $name box lines up with its name")
            assertEquals(20.dp, title.left, "$name sits on the page edge")
            assertEquals(box.right, bounds(command).right + 7.dp, "the $name command ends where its box does")
            assertEquals(60.dp, box.height, "$name box and the gap above it")
        }
    }

    @Test
    fun `pasting a link and key turns Connect on`() = runComposeUiTest {
        var sent: Pair<String, String>? = null
        setContent { GaugeTheme { ManualScreen(null, false, { link, key -> sent = link to key }, {}) } }
        onNodeWithText("Connect").assertIsNotEnabled()
        onNodeWithContentDescription("Link").performTextInput("https://gauge.example.workers.dev")
        onNodeWithContentDescription("Key").performTextInput("made-up-key")
        onNodeWithText("Connect").assertIsEnabled().performClick()
        assertEquals("https://gauge.example.workers.dev" to "made-up-key", sent)
    }

    @Test
    fun `the connected screen follows the same rules`() = runComposeUiTest {
        setContent { GaugeTheme { ConnectedScreen(snapshot(account("alpha")), {}, {}, NOW) } }
        assertSameButtons("Add a widget", "Open the app")
    }
}
