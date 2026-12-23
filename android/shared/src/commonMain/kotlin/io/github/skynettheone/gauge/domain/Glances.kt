package io.github.skynettheone.gauge.domain

import io.github.skynettheone.gauge.data.WidgetLayout
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * One account as a widget shows it: [number] is its key number, [unit] what it counts, [change] what happens next and
 * [short] the same in a few characters. [used] is how full its bar is.
 */
data class Glance(
    val alias: String,
    val number: String,
    val unit: String,
    val change: String,
    val short: String,
    val used: Double,
    val level: Level,
    val blocked: Boolean = false,
    val runsOut: Boolean = false,
)

/** [showUsed] counts up to 100% instead of down to 0%. */
fun glance(a: Account, showUsed: Boolean, now: Instant, zone: TimeZone): Glance {
    val key = tileKey(a, now) ?: return Glance(a.alias, "–", "", "Not known", "", 0.0, Level.Green)
    val used = 100 - key.pctLeft
    val next = key.next
    if (next is NextChange.UsableAgain) {
        val waiting = next.at > now
        return Glance(
            a.alias, if (waiting) formatCountdown(next.at, now) else "Back", "", if (waiting) "until usable" else "probably reset",
            if (waiting) formatReset(next.at, now, zone) else "", used, level(used), blocked = true,
        )
    }
    val at = next?.at?.takeIf { it > now }?.let { formatReset(it, now, zone) }
    val runsOut = next is NextChange.RunsOut && at != null
    return Glance(
        a.alias, "${(if (showUsed) used else key.pctLeft).roundToInt()}%", if (showUsed) "used" else "left",
        key.kind.label + when {
            at == null -> if (next == null) "" else ", probably reset"
            runsOut -> ", out ~$at"
            else -> ", resets $at"
        },
        if (at == null) "" else if (runsOut) "out $at" else at, used, level(used), runsOut = runsOut,
    )
}

/** How a widget is laid out. [Lines] is one short line per account, for the lowest sizes. */
enum class WidgetShape { Lines, Narrow, Compact, Tiles, Every }

/** The shape for a widget with [wide] by [room] dp inside its edges and under its title, at normal text size. [every] is the height all limits need. */
fun widgetShape(wide: Float, room: Float, every: Float, layout: WidgetLayout): WidgetShape = when {
    // Anything else needs three lines of text and their padding.
    room < 98 -> WidgetShape.Lines
    // Beside the best account, names would be cut short. Under it they fit.
    wide >= 200 && wide < 255 && room < 150 -> WidgetShape.Lines
    wide < 200 || wide < 280 && room >= 150 && room < 300 -> WidgetShape.Narrow
    layout == WidgetLayout.Tiles -> WidgetShape.Tiles
    layout == WidgetLayout.Every -> WidgetShape.Every
    room < 197 -> WidgetShape.Compact
    // Only when the whole list fits, so that no row is cut through.
    room >= 300 && room >= every -> WidgetShape.Every
    else -> if (wide < 280) WidgetShape.Narrow else WidgetShape.Tiles
}
