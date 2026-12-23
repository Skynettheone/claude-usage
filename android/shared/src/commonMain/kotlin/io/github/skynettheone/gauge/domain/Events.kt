package io.github.skynettheone.gauge.domain

import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable

@Serializable
sealed interface Event {
    @Serializable
    data class UsableAgain(val alias: String, val kind: LimitKind?, val until: Instant?) : Event

    @Serializable
    data class Past90(val alias: String, val kind: LimitKind, val pct: Double, val resetsAt: Instant?) : Event

    @Serializable
    data class RunningOutEarly(val alias: String, val pct: Double, val outAt: Instant?, val resetsAt: Instant?) : Event

    @Serializable
    data class LoginExpiring(val alias: String, val expiresAt: Instant) : Event

    // The rest only appear in the history.
    @Serializable
    data class Reset(val alias: String, val kind: LimitKind) : Event

    @Serializable
    data class SourceChanged(val to: Source) : Event

    @Serializable
    data class TokenRejected(val alias: String) : Event
}

/** The four notification channels. */
@Serializable
enum class NotifyKind(val label: String) {
    UsableAgain("Usable again"), Past90("Past 90%"), RunningOut("Running out early"), LoginExpiring("Login expiring")
}

val Event.channel: NotifyKind?
    get() = when (this) {
        is Event.UsableAgain -> NotifyKind.UsableAgain
        is Event.Past90 -> NotifyKind.Past90
        is Event.RunningOutEarly -> NotifyKind.RunningOut
        is Event.LoginExpiring -> NotifyKind.LoginExpiring
        is Event.Reset, is Event.SourceChanged, is Event.TokenRejected -> null
    }

/** Quiet from [start] up to [end], which may be past midnight. */
@Serializable
data class QuietHours(val start: LocalTime, val end: LocalTime) {
    operator fun contains(t: LocalTime) = if (start <= end) t >= start && t < end else t >= start || t < end
}

@Serializable
data class NotifyPrefs(
    val enabled: Set<NotifyKind> = NotifyKind.entries.toSet(),
    val quiet: QuietHours? = null,
)

/** What was already sent, so each event fires once per window or per day. Kept between refreshes. */
@Serializable
data class NotifyState(
    val windows: Map<String, Mark> = emptyMap(),
    val days: Map<String, DayCount> = emptyMap(),
) {
    @Serializable
    data class Mark(val at: Instant, val resetsAt: Instant?)

    @Serializable
    data class DayCount(val day: LocalDate, val count: Int)
}

data class LoggedEvent(val event: Event, val notify: Boolean)

data class DiffResult(val events: List<LoggedEvent>, val state: NotifyState)

private const val WARN_PCT = 90
private val LOGIN_WARNING = 3.days

// The laptop and the cloud can report the same reset a moment apart.
private val SAME_WINDOW = 1.hours

private val LimitKind.period get() = if (this == LimitKind.FiveHour) 5.hours else 7.days

/** Compares two snapshots. Every event goes to the history; [LoggedEvent.notify] says which also notify. */
fun diff(
    prev: UsageSnapshot?,
    next: UsageSnapshot,
    state: NotifyState,
    prefs: NotifyPrefs,
    now: Instant,
    zone: TimeZone,
): DiffResult {
    val local = now.toLocalDateTime(zone)
    val quiet = prefs.quiet?.contains(local.time) == true
    val events = mutableListOf<Event>()
    // Marks older than the longest window can't matter any more, nor can accounts that are gone.
    val windows = state.windows.filterValues { now - it.at < 8.days }.toMutableMap()
    val days = state.days.filterValues { it.day == local.date }.toMutableMap()

    fun oncePerWindow(type: String, alias: String, kind: LimitKind, resetsAt: Instant?, event: Event) {
        val key = "$type/$kind/$alias"
        val mark = windows[key]
        val sent = when {
            mark == null -> false
            mark.resetsAt != null && resetsAt != null -> (mark.resetsAt - resetsAt).absoluteValue < SAME_WINDOW
            else -> now - mark.at < kind.period
        }
        if (sent) return
        windows[key] = NotifyState.Mark(now, resetsAt)
        events += event
    }

    fun perDay(type: String, alias: String, max: Int, event: Event) {
        val key = "$type/$alias"
        val count = days[key]?.count ?: 0
        if (count >= max) return
        days[key] = NotifyState.DayCount(local.date, count + 1)
        events += event
    }

    if (prev != null && next.accounts.isNotEmpty() && prev.accounts.isNotEmpty() && prev.shownSource != next.shownSource) {
        events += Event.SourceChanged(next.shownSource)
    }

    for (b in next.accounts) {
        val a = prev?.accounts?.find { it.alias == b.alias }
        if (a != null) {
            val freed = freedLimit(a, b, now)
            if (freed != null) {
                val resetsAt = b.limits[freed]?.resetsAt
                oncePerWindow("usable", b.alias, freed, resetsAt, Event.UsableAgain(b.alias, freed, resetsAt))
            }
            for (kind in LimitKind.entries) {
                val was = a.limits[kind] ?: continue
                val limit = b.limits[kind] ?: continue
                val rolled = windowRolled(was, limit, now)
                if (rolled && limit.pct < was.pct && kind != freed) events += Event.Reset(b.alias, kind)
                if (limit.pct >= WARN_PCT && (was.pct < WARN_PCT || rolled)) {
                    oncePerWindow("past90", b.alias, kind, limit.resetsAt, Event.Past90(b.alias, kind, limit.pct, limit.resetsAt))
                }
            }
            val week = b.limits.sevenDay
            if (week?.willLastToReset == false && !week.isFull &&
                a.limits.sevenDay != null && a.limits.sevenDay.willLastToReset != false
            ) {
                perDay("early", b.alias, 2, Event.RunningOutEarly(b.alias, week.pct, week.projectedExhaustionAt, week.resetsAt))
            }
            if (b.cloudBackup == CloudBackup.TokenInvalid && a.cloudBackup != CloudBackup.TokenInvalid) {
                events += Event.TokenRejected(b.alias)
            }
        }
        // A daily reminder, so it waits for the end of quiet hours instead of being lost in them.
        val expires = b.loginExpiresAt
        if (expires != null && expires > now && expires - now <= LOGIN_WARNING && !quiet) {
            perDay("login", b.alias, 1, Event.LoginExpiring(b.alias, expires))
        }
    }

    return DiffResult(
        events.map { LoggedEvent(it, notify = !quiet && it.channel in prefs.enabled) },
        NotifyState(windows, days),
    )
}

/** Cloud as soon as any account comes from it: the laptop is off. */
val UsageSnapshot.shownSource get() = if (accounts.any { it.source == Source.Cloud }) Source.Cloud else Source.Laptop

/** The limit whose reset made [b] usable, or Fable's when only that was full. Null if nothing was freed. */
private fun freedLimit(a: Account, b: Account, now: Instant): LimitKind? {
    fun freed(kind: LimitKind) = a.limits[kind]?.isFull == true && b.limits[kind]?.isFull == false
    if (isUsable(b, now)) {
        BLOCKING.lastOrNull(::freed)?.let { return it }
        // Blocked by usableAt alone, with no full limit in the reading.
        if (a.usableAt != null && a.usableAt <= now && b.usableAt == null && BLOCKING.none { a.limits[it]?.isFull == true }) {
            BLOCKING.lastOrNull { b.limits[it] != null }?.let { return it }
        }
    }
    return LimitKind.Fable.takeIf(::freed)
}

private fun windowRolled(was: Limit, limit: Limit, now: Instant): Boolean {
    val old = was.resetsAt ?: return false
    return limit.resetsAt?.let { it - old > SAME_WINDOW } ?: (old <= now)
}
