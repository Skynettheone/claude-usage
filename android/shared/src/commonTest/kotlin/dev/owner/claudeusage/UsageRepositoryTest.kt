package dev.owner.claudeusage

import dev.owner.claudeusage.data.RefreshResult
import dev.owner.claudeusage.data.TextStore
import dev.owner.claudeusage.data.UsageApi
import dev.owner.claudeusage.data.UsageRepository
import dev.owner.claudeusage.domain.Pairing
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val BODY = """{"schemaVersion":1,"generatedAt":"2026-12-21T09:59:00Z","accounts":[
{"alias":"alpha","source":"laptop","cloudBackup":"none","limits":{"fiveHour":{"pct":12}}}]}"""

class UsageRepositoryTest {
    private val pairing = Pairing("https://gauge.example.workers.dev", "made-up-key")
    private val good = MockEngine { respond(BODY) }

    private fun repo(engine: MockEngine, store: TextStore = MemoryStore(), online: Boolean = true) =
        UsageRepository(UsageApi(engine) { pairing }, store, isOnline = { online }, now = { NOW })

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
        val r = UsageRepository(UsageApi(good) { null }, MemoryStore(), isOnline = { true }, now = { NOW })
        assertEquals(RefreshResult.NotPaired, r.refresh())
        assertEquals(0, good.requestHistory.size)
    }
}
