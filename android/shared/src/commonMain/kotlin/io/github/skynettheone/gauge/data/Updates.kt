package io.github.skynettheone.gauge.data

import io.github.skynettheone.gauge.domain.UsageJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** [available] is a version newer than this one. [checkedAt] is when GitHub last answered, and [failed] is about the last try. */
data class UpdateState(
    val available: String? = null,
    val checkedAt: Instant? = null,
    val checking: Boolean = false,
    val failed: Boolean = false,
)

/** [triedAt] also counts answers that were no use. [told] is the version the user already knows about. */
@Serializable
private data class SavedUpdate(
    val latest: String? = null,
    val checkedAt: Instant? = null,
    val triedAt: Instant? = null,
    val told: String? = null,
)

@Serializable
private data class Release(@SerialName("tag_name") val tag: String, val assets: List<Asset> = emptyList()) {
    @Serializable
    data class Asset(val name: String)
}

/** Asks GitHub which version of the app is the newest. The question holds nothing about the user or this phone. */
class Updates(
    engine: HttpClientEngine,
    private val store: TextStore,
    private val version: String,
    private val now: () -> Instant = Clock.System::now,
) {
    private val client = HttpClient(engine) {
        expectSuccess = false
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 20_000
        }
    }
    private val current = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = current.asStateFlow()

    private val lock = Mutex()

    @Volatile
    private var saved: SavedUpdate? = null

    suspend fun load() {
        // A check holds the lock while it waits for GitHub, and the app shouldn't open any later for it.
        if (saved == null) lock.withLock { read() }
    }

    /** The user asked, and sees the answer. */
    suspend fun check() = lock.withLock {
        ask()
        current.value.available?.let { save(read().copy(told = it)) }
    }

    /** At most one answer a day. Without an answer, or when GitHub is too busy to give one, the next call tries again. */
    suspend fun checkDaily() = lock.withLock {
        val tried = read().triedAt
        // A time that is still to come means the clock was changed.
        if (tried == null || now() - tried !in Duration.ZERO..1.days) ask()
    }

    /** The daily check, then [post] once for each new version. It waits for the end of quiet hours, and until [post] says it worked. */
    suspend fun inBackground(settings: AppSettings, time: LocalTime, post: suspend (String) -> Boolean) {
        if (!settings.checkUpdates) return
        checkDaily()
        if (settings.notify.quiet?.contains(time) == true) return
        lock.withLock {
            val newer = current.value.available ?: return
            // Together, so a refresh that cancels this one can't leave a version told but not remembered.
            if (read().told != newer) withContext(NonCancellable) { if (post(newer)) save(read().copy(told = newer)) }
        }
    }

    private suspend fun ask() {
        var next = read()
        var failed = true
        current.value = current.value.copy(checking = true, failed = false)
        try {
            val res = client.get(LATEST) { header(HttpHeaders.Accept, "application/vnd.github+json") }
            // Not found is an answer too: there is no release yet.
            if (res.status == HttpStatusCode.OK || res.status == HttpStatusCode.NotFound) next = next.copy(triedAt = now())
            val latest = if (res.status == HttpStatusCode.OK) newest(res.bodyAsText()) else null
            if (latest != null) {
                next = next.copy(latest = latest, checkedAt = now())
                failed = false
            }
        } catch (e: CancellationException) {
            failed = false // it was stopped here, which says nothing about GitHub
            throw e
        } catch (_: Exception) {
            // No network, or an answer that makes no sense. Neither says anything about versions.
        } finally {
            current.value = current.value.copy(checking = false, failed = failed)
        }
        save(next)
    }

    /** Null when that release has no app to download. */
    private fun newest(answer: String): String? {
        val release = UsageJson.decodeFromString<Release>(answer)
        val version = release.tag.removePrefix("v")
        return version.takeIf { numbers(it) != null && release.assets.any { asset -> asset.name == apkName(it) } }
    }

    private suspend fun read(): SavedUpdate = saved ?: (store.readJson() ?: SavedUpdate()).also(::show)

    private suspend fun save(next: SavedUpdate) {
        if (next == saved) return
        show(next)
        store.write(UsageJson.encodeToString(next))
    }

    private fun show(next: SavedUpdate) {
        saved = next
        current.value = current.value.copy(available = next.latest?.takeIf { isNewer(it, version) }, checkedAt = next.checkedAt)
    }

    companion object {
        const val LATEST = "https://api.github.com/repos/Skynettheone/claude-usage/releases/latest"

        /** The release workflow gives the file this name. */
        fun apkName(version: String) = "claude-usage-$version.apk"
    }
}

private fun numbers(version: String): List<Int>? =
    if (Regex("""\d{1,4}\.\d{1,4}\.\d{1,4}""").matches(version)) version.split('.').map(String::toInt) else null

/** 1.10.0 is newer than 1.9.0. Anything that isn't a version is never newer. */
internal fun isNewer(version: String, than: String): Boolean {
    val (a, b) = (numbers(version) ?: return false) to (numbers(than) ?: return false)
    return a.zip(b).firstOrNull { (x, y) -> x != y }?.let { (x, y) -> x > y } == true
}
