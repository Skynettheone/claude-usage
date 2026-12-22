package dev.owner.claudeusage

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
import dev.owner.claudeusage.ui.setup.ConnectScreen
import dev.owner.claudeusage.ui.setup.ConnectedScreen
import dev.owner.claudeusage.ui.setup.ManualScreen
import dev.owner.claudeusage.ui.theme.GaugeTheme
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
        assertEquals(12.dp, b.top - a.bottom, "gap between buttons")
        assertCentred(first, a, beside)
        assertCentred(second, b)
    }

    @Test
    fun `the command has room above the divider`() = runComposeUiTest {
        setContent { GaugeTheme { ConnectScreen(null, checking = false, {}, {}) } }
        // 10 inside the code box, then 14 on each side of the divider.
        val gap = bounds("Scan the code it shows").top - bounds("usage-widget pair").bottom
        assertTrue(gap >= 38.dp, "only $gap between the rows")
    }

    @Test
    fun `status lines are centred over matching buttons`() = runComposeUiTest {
        setContent { GaugeTheme { ConnectScreen("No answer.", checking = false, {}, {}) } }
        assertSameButtons("Scan code", "Enter link and key instead", beside = 30.dp)
        assertCentred("No answer.", bounds("Scan code"))
        assertEquals(16.dp, bounds("Scan code").top - bounds("Your Claude logins never leave the laptop.").bottom)
    }

    @Test
    fun `the typed screen follows the same rules`() = runComposeUiTest {
        setContent { GaugeTheme { ManualScreen("No answer.", { _, _ -> }, {}) } }
        assertSameButtons("Connect", "Scan the code instead")
        assertCentred("No answer.", bounds("Connect"))
        listOf("Link" to "usage-widget status", "Key" to "usage-widget secret phone").forEach { (name, command) ->
            val title = onNodeWithText(name).getUnclippedBoundsInRoot()
            val box = onNodeWithContentDescription(name).getUnclippedBoundsInRoot()
            assertEquals(title.left, box.left, "$name lines up with its box")
            assertEquals(title.left, bounds(command).left, "the $name command lines up with its box")
            assertEquals(48.dp, box.height, "$name box height")
            assertEquals(10.dp, box.top - bounds(command).bottom, "gap above the $name box")
        }
    }

    @Test
    fun `pasting a link and key turns Connect on`() = runComposeUiTest {
        var sent: Pair<String, String>? = null
        setContent { GaugeTheme { ManualScreen(null, { link, key -> sent = link to key }, {}) } }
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
