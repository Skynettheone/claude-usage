package io.github.skynettheone.gauge.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

private val STALE_AFTER = 6.hours
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "now", "2 min ago", "3 h ago", "2 d ago". A time in the future (clock skew) is "now". */
fun formatAge(from: Instant, now: Instant): String {
    val age = now - from
    return if (age < 1.minutes) "now" else "${formatSpan(age)} ago"
}

/** "2 min", "3 h", "2 d". */
fun formatSpan(span: Duration): String = when {
    span < 1.hours -> "${span.inWholeMinutes.coerceAtLeast(1)} min"
    span < 24.hours -> "${span.inWholeHours} h"
    else -> "${span.inWholeDays} d"
}

/** "Today, 05:30", "Yesterday, 21:14", "Tomorrow, 08:30", "Dec 23, 19:30". */
fun formatMoment(at: Instant, now: Instant, zone: TimeZone): String {
    val then = at.toLocalDateTime(zone)
    val day = when (now.toLocalDateTime(zone).date.daysUntil(then.date)) {
        0 -> "Today"
        1 -> "Tomorrow"
        -1 -> "Yesterday"
        else -> then.date.monthDay()
    }
    return "$day, ${then.time.hhmm()}"
}

/** "09:26:03", for the log. */
fun formatClock(at: Instant, zone: TimeZone): String = at.toLocalDateTime(zone).time.let { t ->
    listOf(t.hour, t.minute, t.second).joinToString(":") { it.toString().padStart(2, '0') }
}

/** "05:30" today, "Dec 27" on another day, "probably reset" once passed, "idle" with no window open. */
fun formatReset(resetsAt: Instant?, now: Instant, zone: TimeZone): String {
    if (resetsAt == null) return "idle"
    if (resetsAt < now) return "probably reset"
    val then = resetsAt.toLocalDateTime(zone)
    if (then.date == now.toLocalDateTime(zone).date) return then.time.hhmm()
    return then.date.monthDay()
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

/** "Dec 23". */
fun formatDay(at: Instant, zone: TimeZone): String = at.toLocalDateTime(zone).date.monthDay()

private fun LocalDate.monthDay() = "${MONTHS[month.number - 1]} $day"

private fun LocalTime.hhmm() =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
