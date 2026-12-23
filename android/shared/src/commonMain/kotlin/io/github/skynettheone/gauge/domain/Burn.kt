package io.github.skynettheone.gauge.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

private val KEEP = 8.days

// The laptop and the cloud can report the same reset a moment apart.
private val SAME_WINDOW = 1.hours

/** How much of its 7-day limit each account used in each hour, for the history chart. Hours count from 1970. */
@Serializable
data class Burn(
    val last: Map<String, Reading> = emptyMap(),
    val hours: Map<String, Map<Long, Double>> = emptyMap(),
) {
    @Serializable
    data class Reading(val pct: Double, val resetsAt: Instant?)

    /** Adds what changed since the last reading. The first reading of an account only sets where to count from. */
    fun record(snapshot: UsageSnapshot, now: Instant): Burn {
        val oldest = (now - KEEP).hour
        val readings = mutableMapOf<String, Reading>()
        val spent = mutableMapOf<String, Map<Long, Double>>()
        for (a in snapshot.accounts) {
            val before = last[a.alias]
            val soFar = hours[a.alias].orEmpty().filterKeys { it > oldest }
            spent[a.alias] = soFar
            val week = a.limits.sevenDay
            if (week == null) {
                if (before != null) readings[a.alias] = before
                continue
            }
            val rolled = before?.resetsAt != null &&
                (week.resetsAt?.let { it - before.resetsAt > SAME_WINDOW } ?: (before.resetsAt <= now))
            val used = when {
                before == null -> 0.0
                rolled -> week.pct
                else -> (week.pct - before.pct).coerceAtLeast(0.0)
            }
            // The laptop and the cloud round differently, so within a window the highest reading stands.
            readings[a.alias] =
                if (before == null || rolled) Reading(week.pct, week.resetsAt)
                else Reading(maxOf(week.pct, before.pct), week.resetsAt ?: before.resetsAt)
            val hour = (a.fetchedAt ?: now).hour
            if (used > 0) spent[a.alias] = soFar + (hour to (soFar[hour] ?: 0.0) + used)
        }
        return Burn(readings, spent)
    }

    /** The last 7 days, oldest first. */
    fun byDay(alias: String, now: Instant, zone: TimeZone): List<Pair<LocalDate, Double>> {
        val today = now.toLocalDateTime(zone).date
        val sums = hours[alias].orEmpty().entries
            .groupBy({ Instant.fromEpochSeconds(it.key * 3600).toLocalDateTime(zone).date }, { it.value })
        return (6 downTo 0).map { back ->
            val day = today.minus(DatePeriod(days = back))
            day to sums[day].orEmpty().sum()
        }
    }

    /** The last 24 hours, oldest first. */
    fun byHour(alias: String, now: Instant): List<Pair<Instant, Double>> = (23 downTo 0).map { back ->
        val hour = now.hour - back
        Instant.fromEpochSeconds(hour * 3600) to (hours[alias]?.get(hour) ?: 0.0)
    }
}

private val Instant.hour get() = epochSeconds / 3600
