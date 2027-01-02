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
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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

    /** A Worker whose laptop pushes at [pushedAt], seen on the [onLook]th look after the request. */
    private fun worker(onLook: Int, pushedAt: String = "2026-12-21T10:00:40Z", seen: String = "2026-12-21T09:58:00Z"): MockEngine {
        var looks = -1
        return MockEngine { req ->
            if (req.url.encodedPath == "/refresh") {
                looks = 0
                return@MockEngine respond("""{"askedAt":"2026-12-21T10:00:00Z"}""")
            }
            if (looks >= 0) looks++
            val last = if (looks >= onLook) pushedAt else seen
            respond(USAGE_BODY.replace("\"accounts\"", "\"laptopLastSeen\":\"$last\",\"accounts\""))
        }
    }

    private val MockEngine.asks get() = requestHistory.filter { it.url.encodedPath == "/refresh" }

    @Test
    fun theLaptopIsAskedAndItsNumbersAwaited() = runTest {
        val engine = worker(onLook = 3)
        val r = repo(engine)
        r.refresh()
        assertEquals(true, r.refreshFromLaptop())
        assertEquals(at("2026-12-21T10:00:40Z"), r.cached.value?.snapshot?.laptopLastSeen)
        val ask = engine.asks.single()
        assertEquals("POST", ask.method.value)
        assertEquals("Bearer made-up-key", ask.headers[HttpHeaders.Authorization])
        assertEquals(5, engine.requestHistory.size)
    }

    @Test
    fun aPushFromBeforeTheRequestIsNotTheAnswer() = runTest {
        val r = repo(worker(onLook = 1, pushedAt = "2026-12-21T09:59:50Z"))
        r.refresh()
        assertEquals(false, r.refreshFromLaptop())
    }

    @Test
    fun aLaptopThatIsOffOrAnOldWorkerIsNotWaitedFor() = runTest {
        val off = worker(onLook = 1, seen = "2026-12-21T08:00:00Z")
        repo(off).run { refresh(); assertNull(refreshFromLaptop()) }
        assertEquals(0, off.asks.size)
        val old = MockEngine { if (it.url.encodedPath == "/usage") respond(USAGE_BODY) else respond("", HttpStatusCode.NotFound) }
        repo(old).run { refresh(); assertNull(refreshFromLaptop()) }
        assertEquals(2, old.requestHistory.size)
    }

    @Test
    fun disconnectingEndsTheWait() = runTest {
        val r = repo(worker(onLook = 99))
        r.refresh()
        val wait = async { r.refreshFromLaptop() }
        delay(20_000)
        r.disconnect()
        assertNull(wait.await())
        assertNull(r.cached.value)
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
