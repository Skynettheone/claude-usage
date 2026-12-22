package dev.owner.claudeusage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.owner.claudeusage.data.CachedSnapshot
import dev.owner.claudeusage.data.RefreshResult
import dev.owner.claudeusage.domain.CloudBackup
import dev.owner.claudeusage.domain.Limit
import dev.owner.claudeusage.ui.setup.ConnectScreen
import dev.owner.claudeusage.ui.setup.ConnectedScreen
import dev.owner.claudeusage.ui.setup.ManualScreen
import dev.owner.claudeusage.ui.setup.ScanScreen
import dev.owner.claudeusage.ui.theme.GaugeTheme
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.usage.UsageScreen
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.TimeZone

/** Draws each screen at the boards' 412 px width into build/screens, to compare by eye. */
class ScreenshotTest {
    private fun shoot(name: String, height: Int = 915, fontScale: Float = 1f, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(412 * 2, height * 2, Density(2f, fontScale)) {
            // The 36 px status bar the boards draw.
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
        onNodeWithContentDescription("Link").performTextInput("https://claude-gauge.a-long-account-name.workers.dev")
        waitForIdle()
        val file = File(System.getProperty("screens"), "manual-filled.png").apply { parentFile.mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }

    @Test
    fun scan() = shoot("scan") { ScanScreen({}, {}) {} }

    @Test
    fun usage() = shoot("usage") {
        UsageScreen(CachedSnapshot(four, NOW), false, RefreshResult.Ok, {}, {}, NOW + 2.minutes, TimeZone.UTC)
    }

    @Test
    fun usageOffline() = shoot("usage-offline-large-text", 1000, 1.3f) {
        UsageScreen(CachedSnapshot(four, NOW), false, RefreshResult.Offline, {}, {}, NOW + 7.hours, TimeZone.UTC)
    }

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
