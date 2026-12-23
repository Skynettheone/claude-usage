package io.github.skynettheone.gauge.domain

import kotlin.time.Instant

/** The limits that decide whether an account can be used. Fable limits only the Fable model. */
val BLOCKING = listOf(LimitKind.FiveHour, LimitKind.SevenDay)

val Limit.isFull get() = pct >= 100

fun isUsable(a: Account, now: Instant): Boolean =
    BLOCKING.none { a.limits[it]?.isFull == true } && (a.usableAt == null || a.usableAt <= now)

/** The higher of 5h and 7d, or null when neither is known. */
fun bindingPct(a: Account): Double? = bindingKind(a)?.let { a.limits[it]!!.pct }

private fun bindingKind(a: Account): LimitKind? {
    val five = a.limits.fiveHour
    val seven = a.limits.sevenDay
    return when {
        seven == null -> five?.let { LimitKind.FiveHour }
        five == null || seven.pct >= five.pct -> LimitKind.SevenDay
        else -> LimitKind.FiveHour
    }
}

private val mostUsableFirst =
    compareBy<Account> { bindingPct(it) ?: Double.MAX_VALUE }
        .thenBy { it.limits.sevenDay?.resetsAt ?: Instant.DISTANT_FUTURE }

/** The usable account with the most room. Ties go to the sooner 7-day reset: use it or lose it. */
fun bestAccount(accounts: List<Account>, now: Instant): Account? =
    accounts.filter { isUsable(it, now) && bindingPct(it) != null }.minWithOrNull(mostUsableFirst)

/** When a blocked account can be used again: after every full limit has reset. */
fun freeAt(a: Account, now: Instant): Instant? {
    if (isUsable(a, now)) return null
    val resets = BLOCKING.mapNotNull { a.limits[it]?.takeIf(Limit::isFull)?.resetsAt }
    return (resets + listOfNotNull(a.usableAt)).maxOrNull()
}

fun nextToFree(accounts: List<Account>, now: Instant): Pair<Account, Instant>? =
    accounts.mapNotNull { a -> freeAt(a, now)?.let { a to it } }.minByOrNull { it.second }

sealed interface NextChange {
    val at: Instant

    data class Resets(override val at: Instant) : NextChange
    data class RunsOut(override val at: Instant) : NextChange
    data class UsableAgain(override val at: Instant) : NextChange
}

/** A tile's key number: what is left of the binding limit, and what happens to it next. */
data class TileKey(val kind: LimitKind, val pctLeft: Double, val next: NextChange?)

fun tileKey(a: Account, now: Instant): TileKey? {
    val kind = bindingKind(a) ?: return null
    val limit = a.limits[kind]!!
    val runsOut = limit.projectedExhaustionAt.takeIf { limit.willLastToReset == false }
    val next = when {
        !isUsable(a, now) -> freeAt(a, now)?.let(NextChange::UsableAgain)
        runsOut != null -> NextChange.RunsOut(runsOut)
        else -> limit.resetsAt?.let(NextChange::Resets)
    }
    return TileKey(kind, (100 - limit.pct).coerceIn(0.0, 100.0), next)
}

sealed interface OrderMode {
    data object MostUsable : OrderMode
    data class Custom(val aliases: List<String>) : OrderMode
}

/** Most usable first and blocked last (soonest free first), or the user's order with new accounts after it. */
fun orderAccounts(accounts: List<Account>, mode: OrderMode, hidden: Set<String>, now: Instant): List<Account> {
    val (usable, blocked) = accounts.filter { it.alias !in hidden }.partition { isUsable(it, now) }
    val byUse = usable.sortedWith(mostUsableFirst) + blocked.sortedBy { freeAt(it, now) ?: Instant.DISTANT_FUTURE }
    return when (mode) {
        OrderMode.MostUsable -> byUse
        is OrderMode.Custom -> byUse.sortedBy { a ->
            mode.aliases.indexOf(a.alias).let { if (it < 0) Int.MAX_VALUE else it }
        }
    }
}
