package io.github.skynettheone.gauge.data

import io.github.skynettheone.gauge.domain.NotifyKind
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.UsageJson
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.shownSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

private const val KEEP = 300

@Serializable
enum class LogKind { Refresh, Failure, Alert, Notification, Connection, Setting }

/** What made the phone ask for new numbers. */
@Serializable
enum class RefreshReason(val words: String) {
    Opened("App opened"), ByHand("By hand"), Background("In the background"),
    Widget("From the widget"),
}

@Serializable
data class LogEntry(
    val at: Instant,
    val kind: LogKind,
    val title: String,
    val detail: String = "",
    val reason: RefreshReason? = null,
)

/** What this app did on this phone, newest first. Never holds the link, the key or anything the Worker refused to show. */
class ActivityLog(private val store: TextStore, private val now: () -> Instant = Clock.System::now) {
    private val state = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = state.asStateFlow()

    private val lock = Mutex()
    private var loaded = false

    suspend fun load() = lock.withLock { read() }

    suspend fun add(kind: LogKind, title: String, detail: String = "") = add(LogEntry(now(), kind, title, detail))

    suspend fun refreshed(reason: RefreshReason, result: RefreshResult, snapshot: UsageSnapshot?) {
        val problem = result.problem
        val got = snapshot?.accounts.orEmpty().size.let { "$it account${if (it == 1) "" else "s"}" }
        val from = if (snapshot?.shownSource == Source.Cloud) "cloud backup" else "the laptop"
        if (problem != null) add(LogEntry(now(), LogKind.Failure, problem, reason.words, reason))
        else add(LogEntry(now(), LogKind.Refresh, "Refreshed", "${reason.words}, $got from $from", reason))
    }

    /** Empties the log and returns what was in it, for undo. */
    suspend fun clear(): List<LogEntry> = lock.withLock { read().also { write(emptyList()) } }

    suspend fun restore(old: List<LogEntry>) = lock.withLock { write((read() + old).take(KEEP)) }

    private suspend fun add(entry: LogEntry) = lock.withLock { write((listOf(entry) + read()).take(KEEP)) }

    private suspend fun write(entries: List<LogEntry>) {
        state.value = entries
        store.write(UsageJson.encodeToString(entries))
    }

    private suspend fun read(): List<LogEntry> {
        if (!loaded) {
            state.value = store.readJson<List<LogEntry>>().orEmpty()
            loaded = true
        }
        return state.value
    }
}

/** What went wrong, in a few words. Null when nothing did. */
val RefreshResult.problem: String?
    get() = when (this) {
        RefreshResult.Ok -> null
        RefreshResult.Offline -> "No internet"
        RefreshResult.Unreachable -> "Can't reach your Worker"
        RefreshResult.Unauthorized, RefreshResult.NotPaired -> "This phone's key was refused"
    }

/** Each setting that differs between two versions, as the log names it. */
fun changes(old: AppSettings, new: AppSettings): List<String> = buildList {
    fun onOff(on: Boolean) = if (on) "on" else "off"
    for (kind in NotifyKind.entries) {
        val on = kind in new.notify.enabled
        if (on != kind in old.notify.enabled) add("${kind.label} notifications ${onOff(on)}")
    }
    if (old.checkUpdates != new.checkUpdates) add("Daily update check ${onOff(new.checkUpdates)}")
    if (old.notify.quiet != new.notify.quiet) add("Quiet hours ${onOff(new.notify.quiet != null)}")
    val (was, now) = old.widget to new.widget
    if (was.mode != now.mode) add(if (now.ownOrder) "Accounts in my order" else "Accounts by most usable")
    (now.hidden - was.hidden).forEach { add("$it hidden from widgets") }
    (was.hidden - now.hidden).forEach { add("$it shown in widgets") }
    if (was.showUsed != now.showUsed) add("Numbers show ${if (now.showUsed) "% used" else "% left"}")
    if (was.opacity != now.opacity) add("Widget opacity ${now.opacity}%")
    if (was.textSize != now.textSize) add("Widget text size ${now.textSize}%")
    if (was.layout != now.layout) add("Widget layout ${now.layout.name.lowercase()}")
    if (was.showHeader != now.showHeader) add("Widget title and time ${onOff(now.showHeader)}")
    if (was.showBest != now.showBest) add("Widget best account ${onOff(now.showBest)}")
}
