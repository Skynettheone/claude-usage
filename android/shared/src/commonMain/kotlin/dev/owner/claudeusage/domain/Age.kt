package dev.owner.claudeusage.domain

import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val STALE_AFTER = 6.hours
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "now", "2 min ago", "3 h ago", "2 d ago". A time in the future (clock skew) is "now". */
fun formatAge(from: Instant, now: Instant): String {
    val age = now - from
    return when {
        age < 1.minutes -> "now"
        age < 1.hours -> "${age.inWholeMinutes} min ago"
        age < 24.hours -> "${age.inWholeHours} h ago"
        else -> "${age.inWholeDays} d ago"
    }
}

/** "05:30" today, "Dec 27" on another day, "probably reset" once passed, "idle" with no window open. */
fun formatReset(resetsAt: Instant?, now: Instant, zone: TimeZone): String {
    if (resetsAt == null) return "idle"
    if (resetsAt < now) return "probably reset"
    val then = resetsAt.toLocalDateTime(zone)
    if (then.date == now.toLocalDateTime(zone).date) return then.time.hhmm()
    return "${MONTHS[then.month.number - 1]} ${then.day}"
}

/** "2d 17h", "3h 29m", "29m". Never "0m": under a minute is "1m", and a passed time is "now". */
fun formatCountdown(until: Instant, now: Instant): String {
    val left = until - now
    if (!left.isPositive()) return "now"
    return left.toComponents { days, hours, minutes, _, _ ->
        when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${minutes}m"
            else -> "${minutes.coerceAtLeast(1)}m"
        }
    }
}

/** Old enough for the widget to show its age in amber. */
fun isStale(fetchedAt: Instant, now: Instant): Boolean = now - fetchedAt > STALE_AFTER

private fun kotlinx.datetime.LocalTime.hhmm() =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
