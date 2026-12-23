package io.github.skynettheone.gauge.ui.usage

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.Burn
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.NotifyKind
import io.github.skynettheone.gauge.domain.NotifyPrefs
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.attention
import io.github.skynettheone.gauge.domain.formatAge
import io.github.skynettheone.gauge.domain.formatCountdown
import io.github.skynettheone.gauge.domain.formatMoment
import io.github.skynettheone.gauge.domain.pointsAhead
import io.github.skynettheone.gauge.ui.components.Card
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Notice
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.components.UsageBar
import io.github.skynettheone.gauge.ui.components.Value
import io.github.skynettheone.gauge.ui.longLabel
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Motion
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.wording
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** One account in full. [best] is the account to switch to when this one is running out. */
@Composable
fun DetailScreen(
    a: Account,
    best: String?,
    burn: Burn,
    prefs: NotifyPrefs,
    onCloud: () -> Unit,
    onNotifications: () -> Unit,
    now: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
) = Page(
    a.alias,
    below = {
        val about = listOfNotNull(a.email, a.plan?.let { "$it plan" }).joinToString(", ")
        if (about.isNotEmpty()) Label(about, 14.sp, color = Palette.muted, maxLines = 2)
    },
) {
    val needs = attention(a, now)
    if (needs.isNotEmpty()) {
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
            needs.forEach { val w = it.wording(best, now, zone); Notice(w.icon, w.tint, w.title, w.text) }
        }
    }

    SectionTitle("Limits")
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            for (kind in listOf(LimitKind.SevenDay, LimitKind.Fable, LimitKind.FiveHour)) {
                val limit = a.limits[kind]
                if (limit != null) LimitBlock(kind, limit, now, zone)
            }
            if (LimitKind.entries.all { a.limits[it] == null }) Detail("No numbers for this account yet.")
        }
    }

    if (a.limits.sevenDay != null) History(burn, a.alias, now, zone)

    SectionTitle("Account")
    Group {
        a.loginExpiresAt?.let {
            ListRow(if (it <= now) "Login expired" else "Login expires", trailing = { Value(formatMoment(it, now, zone)) })
        }
        a.fetchedAt?.let {
            val source = if (a.source == Source.Cloud) "Cloud" else "Laptop"
            ListRow("Data from", trailing = { Value("$source, ${formatAge(it, now)}") })
        }
        ListRow("Cloud backup", onClick = onCloud, trailing = {
            when (a.cloudBackup) {
                CloudBackup.Ready -> Value("Ready", chevron = true)
                CloudBackup.None -> Value("Off", chevron = true)
                CloudBackup.TokenInvalid -> Value("Needs a new token", Palette.amberText, true)
            }
        })
        ListRow("Notifications", onClick = onNotifications, trailing = {
            Value(
                when (prefs.enabled.size) {
                    NotifyKind.entries.size -> "All on"
                    0 -> "All off"
                    else -> "${prefs.enabled.size} of ${NotifyKind.entries.size} on"
                },
                chevron = true,
            )
        })
    }
}

@Composable
private fun LimitBlock(kind: LimitKind, limit: Limit, now: Instant, zone: TimeZone) = Column {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Label(kind.longLabel, 15.sp, Modifier.alignByBaseline(), FontWeight.Medium)
        Label("${limit.pct.roundToInt()}%", 20.sp, Modifier.alignByBaseline(), FontWeight.SemiBold, tabular = true)
    }
    UsageBar(limit.pct, Modifier.padding(vertical = 6.dp), limit.expectedPct.takeIf { kind != LimitKind.FiveHour })
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        val resets = limit.resetsAt
        val text = when {
            resets == null -> "Starts when you next use it"
            resets <= now -> "Probably reset"
            else -> "Resets ${formatMoment(resets, now, zone).replace("To", "to")} (${formatCountdown(resets, now).replace(' ', '\u00A0')})"
        }
        Label(text, 13.sp, Modifier.weight(1f), color = Palette.muted)
        val expected = limit.expectedPct
        if (expected != null && kind != LimitKind.FiveHour) {
            if (pointsAhead(limit) != null) Label("Expected ${expected.roundToInt()}%", 13.sp, color = Palette.amberText)
            else Label("On pace", 13.sp, color = Palette.muted)
        }
    }
}

private class Bar(val name: String, val tick: String, val pct: Double)

/** How much of the 7-day limit went in each day or hour. Tapping a bar reads it out above the chart. */
@Composable
private fun History(burn: Burn, alias: String, now: Instant, zone: TimeZone) {
    var hourly by rememberSaveable { mutableStateOf(false) }
    val bars = remember(burn, alias, hourly, now.epochSeconds / 3600, zone) {
        if (hourly) {
            burn.byHour(alias, now).map { (at, pct) ->
                val hour = at.toLocalDateTime(zone).time.toString().take(5)
                val whole = at.toLocalDateTime(zone).hour
                Bar(formatMoment(at, now, zone), if (whole % 6 == 0) hour else "", pct)
            }
        } else {
            burn.byDay(alias, now, zone).mapIndexed { i, (day, pct) ->
                val name = day.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase)
                Bar(if (i == 6) "Today" else name, name, pct)
            }
        }
    }
    SectionTitle("History") {
        Row(Modifier.selectableGroup(), Arrangement.spacedBy(4.dp)) {
            for ((label, isHourly) in listOf("24 hours" to true, "7 days" to false)) {
                val on = hourly == isHourly
                Box(
                    Modifier.selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { hourly = isHourly }
                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    val color by animateColorAsState(if (on) Palette.text else Palette.muted)
                    Label(label, 14.sp, weight = FontWeight.Medium, color = color)
                }
            }
        }
    }
    Card {
        if (bars.all { it.pct <= 0 }) {
            Detail(
                "No use seen in the last ${if (hourly) "24 hours" else "7 days"}. Bars appear as this phone gets new numbers.",
            )
            return@Card
        }
        var picked by remember(hourly) { mutableIntStateOf(bars.lastIndex) }
        val shown = bars[picked.coerceAtMost(bars.lastIndex)]
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Label(shown.name, 15.sp, Modifier.alignByBaseline(), FontWeight.Medium)
            Label(shown.pct.asPercent(), 20.sp, Modifier.alignByBaseline(), FontWeight.SemiBold, tabular = true)
        }
        Detail("Share of the 7d limit used")
        val top = bars.maxOf { it.pct }
        // The bars rise when the chart opens or changes its span.
        val rise = remember(hourly) { Animatable(0f) }
        LaunchedEffect(hourly) { rise.animateTo(1f, tween(450, 0, Motion.ease)) }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp).height(96.dp).selectableGroup()) {
            bars.forEachIndexed { i, bar ->
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(i == picked, remember { MutableInteractionSource() }, null, role = Role.Tab) { picked = i }
                        .semantics { contentDescription = "${bar.name}, ${bar.pct.asPercent()}" },
                    Alignment.BottomCenter,
                ) {
                    val height = if (bar.pct <= 0) 2.dp else (96 * bar.pct / top).dp.coerceAtLeast(4.dp)
                    val color by animateColorAsState(
                        if (i == picked) Palette.text else if (bar.pct <= 0) Palette.raised else Palette.chart,
                    )
                    Box(
                        Modifier.padding(horizontal = 2.dp).widthIn(max = 24.dp).fillMaxWidth().height(height)
                            .graphicsLayer {
                                scaleY = if (bar.pct <= 0) 1f else rise.value
                                transformOrigin = TransformOrigin(0.5f, 1f)
                            }
                            .background(color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            bars.forEach { bar ->
                Box(Modifier.weight(1f), Alignment.Center) {
                    // An hour's name is wider than its bar.
                    if (bar.tick.isNotEmpty()) Label(
                        bar.tick, 11.sp, Modifier.wrapContentWidth(unbounded = true), color = Palette.muted, maxLines = 1, tabular = true,
                    )
                }
            }
        }
    }
}

private fun Double.asPercent() = if (this > 0 && this < 1) "<1%" else "${roundToInt()}%"
