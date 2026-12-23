package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.data.RefreshResult
import io.github.skynettheone.gauge.data.TextStore
import io.github.skynettheone.gauge.data.UsageApi
import io.github.skynettheone.gauge.data.UsageRepository
import io.github.skynettheone.gauge.domain.Pairing
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UsageRepositoryTest {
    private val pairing = Pairing("https://gauge.example.workers.dev", "made-up-key")
    private val good = MockEngine { respond(USAGE_BODY) }

    private fun repo(engine: MockEngine, store: TextStore = MemoryStore(), online: Boolean = true) =
        UsageRepository(UsageApi(engine), MemoryVault(pairing), store, isOnline = { online }, now = { NOW })

    @Test
    fun savedNumbersDoNotWaitForASlowRefresh() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = MemoryStore()
        repo(good, store).refresh()
        val r = repo(MockEngine { gate.await(); respond(USAGE_BODY) }, store)
        r.load()
        val slow = launch { r.refresh() }
        yield()
        withTimeout(1_000) { r.load() }
        assertTrue(slow.isActive)
        gate.complete(Unit)
    }

    private val UsageRepository.alias get() = cached.value?.snapshot?.accounts?.single()?.alias

    @Test
    fun aGoodRefreshSendsThePhoneKeyAndCaches() = runTest {
        val r = repo(good)
        assertNull(r.cached.value)
        assertEquals(RefreshResult.Ok, r.refresh())
        val req = good.requestHistory.single()
        assertEquals("https://gauge.example.workers.dev/usage", req.url.toString())
        assertEquals("Bearer made-up-key", req.headers[HttpHeaders.Authorization])
        assertEquals("alpha", r.alias)
        assertEquals(NOW, r.cached.value?.fetchedLocallyAt)
    }

    @Test
    fun theCacheSurvivesARestart() = runTest {
        val store = MemoryStore()
        repo(good, store).refresh()
        val restarted = repo(good, store)
        restarted.load()
        assertEquals("alpha", restarted.alias)
    }

    @Test
    fun aBrokenCacheFileIsIgnored() = runTest {
        val r = repo(good, MemoryStore("{not json"))
        r.load()
        assertNull(r.cached.value)
    }

    @Test
    fun everyFailureKeepsTheCache() = runTest {
        val store = MemoryStore()
        repo(good, store).refresh()
        val saved = store.text
        val lost = MockEngine { throw IOException("no route") }
        val cases = listOf(
            Triple(lost, false, RefreshResult.Offline),
            Triple(lost, true, RefreshResult.Unreachable),
            Triple(MockEngine { respond("", HttpStatusCode.BadGateway) }, true, RefreshResult.Unreachable),
            Triple(MockEngine { respond("<html>wifi login</html>") }, true, RefreshResult.Unreachable),
            Triple(MockEngine { respond("", HttpStatusCode.Unauthorized) }, true, RefreshResult.Unauthorized),
        )
        for ((engine, online, expected) in cases) {
            val r = repo(engine, store, online)
            r.load()
            assertEquals(expected, r.refresh())
            assertEquals("alpha", r.alias)
            assertEquals(saved, store.text)
        }
    }

    @Test
    fun redirectsAreNotFollowedWithTheKey() = runTest {
        val engine = MockEngine {
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://elsewhere.example"))
        }
        assertEquals(RefreshResult.Unreachable, repo(engine).refresh())
        assertEquals(1, engine.requestHistory.size)
    }

    @Test
    fun anUnpairedPhoneDoesNotCallOut() = runTest {
        val r = UsageRepository(UsageApi(good), MemoryVault(), MemoryStore(), isOnline = { true }, now = { NOW })
        assertEquals(RefreshResult.NotPaired, r.refresh())
        assertEquals(0, good.requestHistory.size)
    }

    @Test
    fun disconnectingForgetsThePairingAndTheNumbers() = runTest {
        val store = MemoryStore()
        val r = repo(good, store)
        r.refresh()
        r.disconnect()
        assertNull(r.cached.value)
        assertEquals(false, r.isPaired())
        assertEquals(RefreshResult.NotPaired, r.refresh())
        assertNull(repo(good, store).apply { load() }.cached.value)
    }

    @Test
    fun eachFreshSnapshotComesWithTheOneBefore() = runTest {
        val seen = mutableListOf<Pair<Int?, Int>>()
        val r = UsageRepository(
            UsageApi(good), MemoryVault(pairing), MemoryStore(), isOnline = { true }, now = { NOW },
            onFresh = { prev, next, _ -> seen += prev?.accounts?.size to next.accounts.size },
        )
        repeat(2) { r.refresh() }
        assertEquals(listOf(null to 1, 1 to 1), seen)
    }
}
