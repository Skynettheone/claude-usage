package io.github.skynettheone.gauge.domain

import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val LAPTOP_QUIET = 25.minutes
private val LOGIN_WARNING = 3.days
private val SOON = 24.hours

/** Something the user may want to act on, for the Alerts screen and the dot on its tab. */
sealed interface Attention {
    val alias: String

    /** Names this one occurrence, so one that was swiped away shows again the next time it happens. */
    val id: String

    data class LoginExpired(override val alias: String, val email: String?, val at: Instant) : Attention {
        override val id get() = "expired $alias $at"
    }

    /** [at] is null when the forecast has already passed. */
    data class RunsOut(override val alias: String, val pct: Double, val at: Instant?, val resetsAt: Instant?) : Attention {
        override val id get() = "runs out $alias $resetsAt"
    }

    data class LoginExpiring(override val alias: String, val email: String?, val at: Instant) : Attention {
        override val id get() = "expiring $alias $at"
    }

    data class NeedsToken(override val alias: String) : Attention {
        override val id get() = "token $alias"
    }
}

/** Worst first. */
fun attention(snapshot: UsageSnapshot, now: Instant): List<Attention> = snapshot.accounts.flatMap { attention(it, now) }
    .sortedBy {
        when (it) {
            is Attention.LoginExpired -> 0
            is Attention.RunsOut -> 1
            is Attention.LoginExpiring -> 2
            is Attention.NeedsToken -> 3
        }
    }

fun attention(a: Account, now: Instant): List<Attention> = buildList {
    val expires = a.loginExpiresAt
    if (expires != null && expires <= now) add(Attention.LoginExpired(a.alias, a.email, expires))
    val week = a.limits.sevenDay
    if (week?.willLastToReset == false && !week.isFull && (week.resetsAt == null || week.resetsAt > now)) {
        add(Attention.RunsOut(a.alias, week.pct, week.projectedExhaustionAt?.takeIf { it > now }, week.resetsAt))
    }
    if (expires != null && expires > now && expires - now <= LOGIN_WARNING) {
        add(Attention.LoginExpiring(a.alias, a.email, expires))
    }
    if (a.cloudBackup == CloudBackup.TokenInvalid) add(Attention.NeedsToken(a.alias))
}

/** The next good news: a limit that resets, or with no [kind], an account that is usable again. */
data class Upcoming(val alias: String, val kind: LimitKind?, val at: Instant)

/** When each blocked account is usable again, and what else resets within a day. Soonest first. */
fun upcoming(snapshot: UsageSnapshot, now: Instant): List<Upcoming> = snapshot.accounts.flatMap { a ->
    if (!isUsable(a, now)) {
        listOfNotNull(freeAt(a, now)?.let { Upcoming(a.alias, null, it) })
    } else {
        BLOCKING.mapNotNull { kind ->
            val limit = a.limits[kind]?.takeIf { it.pct > 0 } ?: return@mapNotNull null
            limit.resetsAt?.takeIf { it - now <= SOON }?.let { Upcoming(a.alias, kind, it) }
        }
    }
}.filter { it.at > now }.sortedBy { it.at }

/**
 * How long the laptop has been quiet, or null while it is sending. Judged at the time the Worker answered,
 * so a phone without internet doesn't blame the laptop.
 */
fun laptopOffFor(snapshot: UsageSnapshot, now: Instant): Duration? {
    val seen = snapshot.laptopLastSeen ?: return null
    return if (snapshot.generatedAt - seen > LAPTOP_QUIET) now - seen else null
}

/** Names the time the laptop has been off for, like [Attention.id]. */
fun laptopOffId(snapshot: UsageSnapshot) = "laptop ${snapshot.laptopLastSeen}"

/** Everything that can be swiped away now. Anything else that was swiped away is over and can be forgotten. */
fun alertIds(snapshot: UsageSnapshot, now: Instant): Set<String> = buildSet {
    attention(snapshot, now).mapTo(this) { it.id }
    if (laptopOffFor(snapshot, now) != null) add(laptopOffId(snapshot))
}

/** How many points further along than an even pace, when the limit won't last to its reset. */
fun pointsAhead(limit: Limit): Int? =
    if (limit.willLastToReset != false || limit.expectedPct == null) null
    else (limit.pct - limit.expectedPct).roundToInt().takeIf { it > 0 }
