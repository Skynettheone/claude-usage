package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.data.UsageApi
import io.github.skynettheone.gauge.data.UsageRepository
import io.github.skynettheone.gauge.domain.Level
import io.github.skynettheone.gauge.domain.Pairing
import io.github.skynettheone.gauge.domain.level
import io.github.skynettheone.gauge.ui.setup.PairingFlow
import io.github.skynettheone.gauge.ui.setup.PairingState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PairingFlowTest {
    private val vault = MemoryVault()

    private fun flow(online: Boolean = true, engine: MockEngine = MockEngine { respond(USAGE_BODY) }) =
        PairingFlow(UsageRepository(UsageApi(engine), vault, MemoryStore(), isOnline = { online }, now = { NOW }))

    @Test
    fun aGoodCodeConnectsAndOnlyThenSavesTheKey() = runTest {
        val f = flow()
        assertEquals(PairingState.Start(), f.state.value)
        f.submit("cuw1:https://gauge.example.workers.dev#made-up-key")
        assertEquals("alpha", assertIs<PairingState.Connected>(f.state.value).snapshot.accounts.single().alias)
        assertEquals(Pairing("https://gauge.example.workers.dev", "made-up-key"), vault.pairing)
    }

    @Test
    fun aBadCodeSaysWhyWithoutCallingOut() = runTest {
        val engine = MockEngine { respond(USAGE_BODY) }
        val f = flow(engine = engine)
        f.submit("https://example.com/menu")
        assertEquals(PairingState.Start("This isn't a Claude Usage pairing code."), f.state.value)
        assertEquals(0, engine.requestHistory.size)
    }

    @Test
    fun aFailedCheckKeepsTheOldPairing() = runTest {
        val old = Pairing("https://old.example", "old-key")
        vault.pairing = old
        val lost = MockEngine { throw IOException("no route") }
        val cases = listOf(
            flow(engine = MockEngine { respond("", HttpStatusCode.Unauthorized) }) to "refused this key",
            flow(engine = lost) to "Can't reach",
            flow(online = false, engine = lost) to "No internet",
        )
        for ((f, text) in cases) {
            f.submit("cuw1:https://gauge.example.workers.dev#made-up-key")
            val error = assertIs<PairingState.Start>(f.state.value).error.orEmpty()
            assertTrue(text in error, error)
            assertTrue("made-up-key" !in error)
            assertEquals(old, vault.pairing)
        }
    }

    @Test
    fun typingTheLinkAndKeyWorksLikeScanning() = runTest {
        val engine = MockEngine { respond(USAGE_BODY) }
        val f = flow(engine = engine)
        f.enterManually()
        assertEquals(PairingState.Manual(), f.state.value)
        f.submit(link = "http://gauge.example.workers.dev", key = "k")
        assertEquals(PairingState.Manual("The address must start with https://."), f.state.value)
        f.submit(link = " https://gauge.example.workers.dev/ ", key = " made-up-key ")
        assertIs<PairingState.Connected>(f.state.value)
        assertEquals("Bearer made-up-key", engine.requestHistory.single().headers[HttpHeaders.Authorization])
        f.enterManually()
        f.back()
        assertNull(assertIs<PairingState.Start>(f.state.value).error)
    }

    @Test
    fun typedTextStaysOnScreenWhileItIsChecked() = runTest {
        lateinit var f: PairingFlow
        val seen = mutableListOf<PairingState>()
        f = flow(engine = MockEngine { seen += f.state.value; respond(USAGE_BODY) })
        f.submit(link = "https://gauge.example.workers.dev", key = "made-up-key")
        f.submit("cuw1:https://gauge.example.workers.dev#made-up-key")
        assertEquals(listOf<PairingState>(PairingState.Checking(true), PairingState.Checking(false)), seen)
    }

    @Test
    fun aRefusedCameraPointsToTyping() {
        val f = flow()
        f.scan()
        assertEquals(PairingState.Scanning, f.state.value)
        f.cameraRefused()
        assertTrue("enter the link and key" in assertIs<PairingState.Start>(f.state.value).error.orEmpty())
    }

    @Test
    fun levelsChangeAt70And90() {
        assertEquals(
            listOf(Level.Green, Level.Amber, Level.Amber, Level.Red),
            listOf(69.9, 70.0, 89.9, 90.0).map(::level),
        )
    }
}
