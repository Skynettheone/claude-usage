package dev.owner.claudeusage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.owner.claudeusage.domain.CloudBackup
import dev.owner.claudeusage.domain.Limit
import dev.owner.claudeusage.ui.setup.ConnectScreen
import dev.owner.claudeusage.ui.setup.ConnectedScreen
import dev.owner.claudeusage.ui.setup.ManualScreen
import dev.owner.claudeusage.ui.theme.GaugeTheme
import dev.owner.claudeusage.ui.theme.Palette
import java.io.File
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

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
    fun manual() = shoot("manual") { ManualScreen("The address must start with https://.", { _, _ -> }, {}) }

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
