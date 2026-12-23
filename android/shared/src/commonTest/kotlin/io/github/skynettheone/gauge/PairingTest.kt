package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.domain.Pairing
import io.github.skynettheone.gauge.domain.parsePairing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PairingTest {
    @Test
    fun stripsTheTrailingSlashAndSurroundingSpace() {
        assertEquals(Pairing("https://x.workers.dev", "k"), parsePairing(" cuw1:https://x.workers.dev/#k\n").getOrThrow())
    }

    @Test
    fun refusesAnythingThatIsNotAnHttpsPairingCode() {
        listOf(
            "cuw1:http://x.workers.dev#k", // not https
            "cuw1:https://x.workers.dev", // no key
            "cuw1:https://x.workers.dev#", // empty key
            "cuw1:https://#k", // no host
            "cuw1:https://a b.dev#k",
            "cuw2:https://x.workers.dev#k", // unknown version
            "https://x.workers.dev#k",
            "",
        ).forEach { assertTrue(parsePairing(it).isFailure, it) }
    }

    @Test
    fun theKeyNeverShowsInErrorsOrToString() {
        assertFalse("sekret" in parsePairing("cuw1:http://x.dev#sekret").exceptionOrNull().toString())
        assertFalse("sekret" in Pairing("https://x.dev", "sekret").toString())
    }
}
