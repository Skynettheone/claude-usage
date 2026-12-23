package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.data.AppSettings
import io.github.skynettheone.gauge.data.Updates
import io.github.skynettheone.gauge.data.isNewer
import io.github.skynettheone.gauge.domain.NotifyPrefs
import io.github.skynettheone.gauge.domain.QuietHours
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalTime
import kotlinx.io.IOException

fun release(version: String, file: String = "claude-usage-$version.apk") =
    """{"tag_name":"v$version","draft":false,"assets":[{"name":"$file","size":1}],"body":"Notes"}"""

class UpdatesTest {
    private var time = NOW
    private var status = HttpStatusCode.OK
    private var answer = release("1.1.0")
    private var offline = false
    private var gate: CompletableDeferred<Unit>? = null
    private val github = MockEngine {
        gate?.await()
        if (offline) throw IOException("no route")
        respond(answer, status)
    }
    private val store = MemoryStore()
    private val noon = LocalTime(12, 0)
    private val told = mutableListOf<String>()

    private fun updates(version: String = "1.0.0") = Updates(github, store, version) { time }
    private val Updates.available get() = state.value.available
    private val asked get() = github.requestHistory.size

    @Test
    fun versionsCompareByNumber() {
        assertTrue(isNewer("1.10.0", "1.9.9"))
        assertTrue(isNewer("2.0.0", "1.99.99"))
        assertFalse(isNewer("1.0.0", "1.0.0"))
        assertFalse(isNewer("1.0.9", "1.1.0"))
        assertFalse(isNewer("1.1.0-beta", "1.0.0"))
        assertFalse(isNewer("1.1.0", ""))
    }

    @Test
    fun aNewerVersionIsFoundAndTheQuestionSaysNothingAboutTheUser() = runTest {
        val u = updates()
        u.check()
        assertEquals("1.1.0", u.available)
        assertEquals(NOW, u.state.value.checkedAt)
        assertFalse(u.state.value.checking)
        val request = github.requestHistory.single()
        assertEquals(Updates.LATEST, request.url.toString())
        assertNull(request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun theSameOrAnOlderVersionIsNoUpdate() = runTest {
        for (mine in listOf("1.1.0", "1.2.0")) updates(mine).run {
            check()
            assertNull(available)
            assertFalse(state.value.failed)
        }
    }

    @Test
    fun anAnswerThatMakesNoSenseIsAFailureAndOffersNothing() = runTest {
        for (odd in listOf("", "<html>", "{}", release("../../evil"), release("1.1.0", "notes.txt"))) {
            answer = odd
            val u = updates()
            u.check()
            assertNull(u.available, odd)
            assertTrue(u.state.value.failed, odd)
        }
    }

    @Test
    fun aFailureKeepsTheUpdateAlreadyFound() = runTest {
        val u = updates()
        u.check()
        status = HttpStatusCode.Forbidden
        u.check()
        assertEquals("1.1.0", u.available)
        assertTrue(u.state.value.failed)
        assertEquals(NOW, u.state.value.checkedAt)
    }

    @Test
    fun itAsksOnceADayEvenWhenThereIsNoReleaseYet() = runTest {
        status = HttpStatusCode.NotFound
        updates().checkDaily()
        time += 23.hours
        updates().checkDaily()
        assertEquals(1, asked)
        time += 2.hours
        updates().checkDaily()
        assertEquals(2, asked)
    }

    @Test
    fun withoutANetworkItTriesAgainNextTime() = runTest {
        offline = true
        val u = updates()
        u.checkDaily()
        assertTrue(u.state.value.failed)
        offline = false
        time += 15.minutes
        u.checkDaily()
        assertEquals("1.1.0", u.available)
    }

    @Test
    fun aBusyGitHubIsAskedAgainNextTime() = runTest {
        for (busy in listOf(HttpStatusCode.Forbidden, HttpStatusCode.TooManyRequests, HttpStatusCode.BadGateway)) {
            status = busy
            updates().checkDaily()
        }
        assertEquals(3, asked)
        status = HttpStatusCode.OK
        assertEquals("1.1.0", updates().run { checkDaily(); available })
    }

    @Test
    fun openingTheAppDoesNotWaitForASlowCheck() = runTest {
        gate = CompletableDeferred()
        val u = updates()
        val slow = launch { u.checkDaily() }
        while (!u.state.value.checking) yield()
        withTimeout(1_000) { u.load() }
        assertTrue(slow.isActive)
        slow.cancelAndJoin()
        // Stopped by us, so it isn't GitHub's failure, and it doesn't count as today's check.
        assertFalse(u.state.value.checking)
        assertFalse(u.state.value.failed)
        gate = null
        u.checkDaily()
        assertEquals("1.1.0", u.available)
    }

    @Test
    fun aVersionToldJustBeforeBeingStoppedIsNotToldAgain() = runTest {
        val u = updates()
        lateinit var stop: () -> Unit
        val work = launch {
            stop = { coroutineContext.job.cancel() }
            u.inBackground(AppSettings(), noon) {
                told += it
                stop()
                yield()
                true
            }
        }
        work.join()
        updates().background()
        assertEquals(listOf("1.1.0"), told)
    }

    @Test
    fun aClockSetBackDoesNotStopTheChecks() = runTest {
        updates().checkDaily()
        time -= 48.hours
        updates().checkDaily()
        assertEquals(2, asked)
    }

    @Test
    fun theUpdateIsRememberedAndGoneOnceInstalled() = runTest {
        updates().check()
        assertEquals("1.1.0", updates().run { load(); available })
        assertNull(updates("1.1.0").run { load(); available })
        assertEquals(1, asked)
    }

    private suspend fun Updates.background(settings: AppSettings = AppSettings(), at: LocalTime = noon, works: Boolean = true) =
        inBackground(settings, at) { version -> works.also { if (it) told += version } }

    @Test
    fun eachVersionIsToldOnce() = runTest {
        updates().background()
        updates().background()
        assertEquals(listOf("1.1.0"), told)
        answer = release("1.2.0")
        time += 25.hours
        updates().background()
        assertEquals(listOf("1.1.0", "1.2.0"), told)
    }

    @Test
    fun itWaitsForQuietHoursAndForPermission() = runTest {
        val night = AppSettings(NotifyPrefs(quiet = QuietHours(LocalTime(0, 0), LocalTime(7, 0))))
        updates().background(night, LocalTime(3, 0))
        updates().background(night, works = false)
        assertEquals(emptyList(), told)
        updates().background(night)
        assertEquals(listOf("1.1.0"), told)
        assertEquals(1, asked)
    }

    @Test
    fun turnedOffItNeverAsks() = runTest {
        updates().background(AppSettings(checkUpdates = false))
        assertEquals(0, asked)
        assertEquals(emptyList(), told)
    }

    @Test
    fun whatTheUserSawInTheAppIsNotToldAgain() = runTest {
        updates().check()
        updates().background()
        assertEquals(emptyList(), told)
    }
}
