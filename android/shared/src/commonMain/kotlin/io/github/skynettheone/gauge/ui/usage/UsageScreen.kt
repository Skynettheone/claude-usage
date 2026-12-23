package io.github.skynettheone.gauge.ui.usage

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.data.AppSettings
import io.github.skynettheone.gauge.data.CachedSnapshot
import io.github.skynettheone.gauge.data.RefreshResult
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.Attention
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.NextChange
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.attention
import io.github.skynettheone.gauge.domain.bestAccount
import io.github.skynettheone.gauge.domain.bindingPct
import io.github.skynettheone.gauge.domain.formatAge
import io.github.skynettheone.gauge.domain.formatCountdown
import io.github.skynettheone.gauge.domain.formatDay
import io.github.skynettheone.gauge.domain.formatMoment
import io.github.skynettheone.gauge.domain.formatReset
import io.github.skynettheone.gauge.domain.formatSpan
import io.github.skynettheone.gauge.domain.isStale
import io.github.skynettheone.gauge.domain.laptopOffFor
import io.github.skynettheone.gauge.domain.laptopOffId
import io.github.skynettheone.gauge.domain.nextToFree
import io.github.skynettheone.gauge.domain.orderAccounts
import io.github.skynettheone.gauge.domain.tileKey
import io.github.skynettheone.gauge.ui.Note
import io.github.skynettheone.gauge.ui.components.Card
import io.github.skynettheone.gauge.ui.components.Chip
import io.github.skynettheone.gauge.ui.components.Command
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.IconButton
import io.github.skynettheone.gauge.ui.components.Notice
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.PullToRefresh
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.components.UsageBar
import io.github.skynettheone.gauge.ui.components.UsageMark
import io.github.skynettheone.gauge.ui.components.rememberTurn
import io.github.skynettheone.gauge.ui.components.wide
import io.github.skynettheone.gauge.ui.note
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.theme.Reveal
import io.github.skynettheone.gauge.ui.wording
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** Where a tap on the Usage screen leads. */
class UsageActions(
    val refresh: () -> Unit = {},
    val pair: () -> Unit = {},
    val account: (alias: String) -> Unit = {},
    val alerts: () -> Unit = {},
    val cloud: () -> Unit = {},
    val order: () -> Unit = {},
    val dismiss: (id: String, title: String) -> Unit = { _, _ -> },
    val dismissProblem: () -> Unit = {},
)

/** Every account and limit, and anything wrong at the top until it is swiped away. */
@Composable
fun UsageScreen(
    cached: CachedSnapshot?,
    refreshing: Boolean,
    lastResult: RefreshResult?,
    actions: UsageActions,
    now: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
    settings: AppSettings = AppSettings(),
) = PullToRefresh(actions.refresh) {
    Page(
        "Claude Usage",
        action = { RefreshButton(refreshing, actions.refresh) },
        below = { if (cached != null) Age(cached, refreshing, now) },
    ) {
        val snapshot = cached?.snapshot
        val dismissed = settings.dismissed
        val used = settings.widget.showUsed
        val off = snapshot?.let { laptopOffFor(it, now) }
        val gap = Modifier.padding(top = 10.dp)
        Column(Modifier.padding(top = 14.dp)) {
            Reveal(lastResult.takeIf { it != RefreshResult.Ok }) { Box(gap) { Problem(it, cached, now, actions) } }
            if (snapshot == null) {
                if (refreshing) Label("Getting your usage…", 15.sp, gap, color = Palette.muted)
            } else if (snapshot.accounts.isEmpty()) {
                Box(gap) { NoAccounts() }
            } else {
                Reveal(off?.takeIf { laptopOffId(snapshot) !in dismissed }) {
                    Box(gap) {
                        val title = "Laptop off for ${formatSpan(it)}"
                        Notice(
                            Icons.laptop, Palette.blueText, title,
                            if (snapshot.accounts.any { a -> a.source == Source.Cloud }) "The cloud is checking your accounts instead."
                            else "These are its last numbers. New ones come when it is back on.",
                            onSwipe = { actions.dismiss(laptopOffId(snapshot), title) },
                        )
                    }
                }
                Box(gap) { BestNow(snapshot.accounts, used, now, zone, actions.account) }
                // An account that runs out early says so on its own card below.
                val needs = attention(snapshot, now).filter { it !is Attention.RunsOut && it.id !in dismissed }
                Reveal(needs.ifEmpty { null }) { Box(gap) { NeedsYou(it, now, zone, actions) } }
            }
        }
        if (snapshot != null && snapshot.accounts.isNotEmpty()) {
            SectionTitle("Accounts") {
                // Says how the list is sorted, and leads to where that is chosen.
                Label(
                    if (settings.widget.ownOrder) "My order" else "Most usable first", 13.sp,
                    Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = actions.order).padding(horizontal = 12.dp, vertical = 6.dp)
                        .offset(x = 12.dp),
                    color = Palette.muted,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                orderAccounts(snapshot.accounts, settings.widget.mode, emptySet(), now).forEach {
                    // Keeps each account's gauges its own when the order changes.
                    key(it.alias) { AccountCard(it, off != null, used, now, zone, { actions.account(it.alias) }, actions.cloud) }
                }
            }
            Legend(snapshot.accounts)
        }
    }
}

@Composable
private fun RefreshButton(refreshing: Boolean, onRefresh: () -> Unit) {
    val angle = rememberTurn(refreshing)
    val turn = Modifier.graphicsLayer { rotationZ = angle.value }
    // The arrow itself ends on the page edge, above the cards' right side; its touch area reaches past it.
    IconButton(Icons.refresh, "Refresh", onRefresh, Modifier.offset(x = 15.dp), enabled = !refreshing, iconModifier = turn)
}

/** Where the newest reading came from, and how old it is. */
@Composable
private fun Age(cached: CachedSnapshot, refreshing: Boolean, now: Instant) {
    val newest = cached.snapshot.accounts.filter { it.fetchedAt != null }.maxByOrNull { it.fetchedAt!! }
    val at = newest?.fetchedAt ?: cached.fetchedLocallyAt
    val cloud = newest?.source == Source.Cloud
    val color = when {
        isStale(at, now) -> Palette.amberText
        cloud -> Palette.blueText
        else -> Palette.muted
    }
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Icon(if (cloud) Icons.cloud else Icons.laptop, 14.dp, color)
        val source = if (cloud) "From cloud backup" else "From laptop"
        Label("$source, ${if (refreshing) "updating…" else formatAge(at, now)}", 13.sp, color = color)
    }
}

@Composable
private fun Problem(result: RefreshResult, cached: CachedSnapshot?, now: Instant, actions: UsageActions) {
    val showing = cached?.let { "These numbers are from ${formatAge(it.fetchedLocallyAt, now).let { age -> if (age == "now") "just now" else age }}." }
        ?: "There are no saved numbers yet."
    when (result) {
        RefreshResult.Offline -> Notice(
            Icons.offline, Palette.amberText, "No internet",
            "$showing Limits that should have reset since then say probably reset.",
            "Try again", actions.refresh, actions.dismissProblem,
        )
        RefreshResult.Unreachable -> Notice(
            Icons.cloud, Palette.amberText, "Can't reach your Worker", showing,
            "Try again", actions.refresh, actions.dismissProblem,
        )
        RefreshResult.Unauthorized, RefreshResult.NotPaired -> Notice(
            Icons.key, Palette.redText, "This phone's key was refused",
            "It may have been replaced on the laptop. Pair again to get new numbers.",
            "Pair again", actions.pair, actions.dismissProblem,
        )
        RefreshResult.Ok -> {}
    }
}

@Composable
private fun NoAccounts() = Card {
    Icon(Icons.people, 20.dp, Palette.muted)
    Label("No accounts yet", 15.sp, Modifier.padding(top = 12.dp, bottom = 4.dp), FontWeight.Medium)
    Detail("Add one in cswap on the laptop and it appears here within 10 minutes.")
    Spacer(Modifier.height(12.dp))
    Command("cswap add")
}

/** The answer the app exists for: which account to use, or when the next one is back. */
@Composable
private fun BestNow(accounts: List<Account>, used: Boolean, now: Instant, zone: TimeZone, onOpen: (String) -> Unit) {
    val best = bestAccount(accounts, now)
    if (best != null) {
        val key = tileKey(best, now)!!
        Card(fill = Palette.greenCard, edge = Palette.greenEdge, onClick = { onOpen(best.alias) }) {
            Headline(
                "Best now", best.alias, "${(if (used) 100 - key.pctLeft else key.pctLeft).roundToInt()}%",
                "${if (used) "used" else "left"} of ${key.kind.label}" + (key.next as? NextChange.Resets)?.let {
                    val at = formatReset(it.at, now, zone)
                    if (it.at <= now) ", $at" else ", resets $at"
                }.orEmpty(),
                Palette.greenNote, Palette.greenText,
            )
        }
    } else {
        val (next, at) = nextToFree(accounts, now) ?: return
        Card(onClick = { onOpen(next.alias) }) {
            Headline("Next to free up", next.alias, formatCountdown(at, now), formatMoment(at, now, zone), Palette.muted, Palette.amberText)
        }
    }
}

@Composable
private fun Headline(name: String, alias: String, number: String, under: String, quiet: Color, strong: Color) = Column {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Label(name, 13.sp, color = quiet)
        Label(under, 13.sp, Modifier.padding(start = 12.dp), color = quiet, maxLines = 1)
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
        Label(alias, 24.sp, Modifier.weight(1f).alignByBaseline(), FontWeight.SemiBold, maxLines = 1)
        Label(number, 24.sp, Modifier.padding(start = 12.dp).alignByBaseline(), FontWeight.SemiBold, strong, maxLines = 1, tabular = true)
    }
}

/** The first thing that needs the user, and how many more there are. Swiping it away brings the next one. */
@Composable
private fun NeedsYou(needs: List<Attention>, now: Instant, zone: TimeZone, actions: UsageActions) = AnimatedContent(
    needs,
    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(100)) using SizeTransform(clip = false) },
    contentKey = { it.first().id },
) {
    val first = it.first()
    val words = first.wording(null, now, zone)
    val more = it.size - 1
    Notice(
        words.icon, words.tint, words.title, words.text,
        if (more > 0) "$more more in Alerts" else null,
        if (more > 0) actions.alerts else { { actions.account(first.alias) } },
        onSwipe = { actions.dismiss(first.id, words.title) },
    )
}

@Composable
private fun AccountCard(a: Account, laptopOff: Boolean, used: Boolean, now: Instant, zone: TimeZone, onOpen: () -> Unit, onCloud: () -> Unit) {
    val old = laptopOff && a.source == Source.Laptop && a.cloudBackup != CloudBackup.Ready
    Card(padding = PaddingValues(start = 16.dp, top = 18.dp, end = 16.dp), onClick = onOpen) {
        // The name, its plan and its state stand on one line, with the gauge and the plan centred on the letters rather than on the row.
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            val middle = with(LocalDensity.current) { 5.5.sp.roundToPx() }
            val centred = { it: Measured -> it.measuredHeight / 2 + middle }
            Row(Modifier.weight(1f).alignByBaseline(), Arrangement.spacedBy(10.dp)) {
                UsageMark(bindingPct(a), old, Modifier.alignBy(centred))
                val color = if (old) Palette.muted else Palette.text
                Label(a.alias, 16.sp, Modifier.weight(1f, fill = false).alignByBaseline(), FontWeight.SemiBold, color, maxLines = 1)
                if (a.plan != null) Chip(a.plan, Modifier.alignBy(centred))
            }
            Standing(a, old, used, now, zone, Modifier.alignByBaseline())
        }
        // Under the name, past the mark in front of it.
        if (a.email != null) Label(a.email, 13.sp, Modifier.padding(start = 26.dp, top = 4.dp), color = Palette.muted, maxLines = 1)
        Spacer(Modifier.height(14.dp))
        LimitRows(a, old, now, zone)
        Foot(a, note(a, laptopOff, now), now, zone, onCloud)
    }
}

/** Below a hairline: how the account is doing, and how long its login lasts. */
@Composable
private fun Foot(a: Account, note: Note?, now: Instant, zone: TimeZone, onCloud: () -> Unit) {
    val login = a.loginExpiresAt?.takeIf { it > now }
    if (note == null && login == null) return Spacer(Modifier.height(10.dp))
    // The rows above have space of their own. With it, there is as much above the line as under it, and as at the top of the card.
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(1.dp).background(Palette.border))
    val opens = if (note?.opensCloud == true) Modifier.clickable(role = Role.Button, onClick = onCloud) else Modifier
    Row(Modifier.fillMaxWidth().then(opens).padding(vertical = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (note != null) {
            Icon(note.icon, 14.dp, note.color)
            Label(note.text, 12.sp, Modifier.weight(1f), color = note.color)
        } else Spacer(Modifier.weight(1f))
        if (note?.opensCloud == true) Icon(Icons.chevronRight, 14.dp, note.color)
        else if (login != null) {
            Label("Login to ${formatDay(login, zone)}", 12.sp, color = if (login - now < 3.days) Palette.amberText else Palette.muted, maxLines = 1)
        }
    }
}

/** The one thing to know about an account, opposite its name. */
@Composable
private fun Standing(a: Account, old: Boolean, used: Boolean, now: Instant, zone: TimeZone, modifier: Modifier) {
    val key = tileKey(a, now)
    val next = key?.next
    val (text, color) = when {
        old -> (a.fetchedAt?.let { "${formatSpan(now - it)} old" } ?: "Old") to Palette.amberText
        key == null -> "Not known" to Palette.muted
        next is NextChange.UsableAgain ->
            (if (next.at <= now) "Probably back" else "Back ${formatReset(next.at, now, zone)}") to Palette.redText
        next is NextChange.RunsOut && next.at > now -> "Out ~${formatReset(next.at, now, zone)}" to Palette.amberText
        else -> (if (used) "${(100 - key.pctLeft).roundToInt()}% used" else "${key.pctLeft.roundToInt()}% left") to
            (if (key.pctLeft <= 10) Palette.redText else Palette.muted)
    }
    Label(text, 14.sp, modifier, FontWeight.Medium, color, maxLines = 1, tabular = true)
}

@Composable
private fun LimitRows(a: Account, old: Boolean, now: Instant, zone: TimeZone) {
    val limits = LimitKind.entries.mapNotNull { kind -> a.limits[kind]?.let { kind to it } }
    val resets = limits.map { (_, limit) -> formatReset(limit.resetsAt, now, zone) }
    // "probably reset" needs more room than a date, and every bar in a card ends at the same place.
    val resetWidth = (if (resets.any { it.length > 7 }) 88 else 48).sp.wide()
    limits.forEachIndexed { i, (kind, limit) -> LimitRow(kind, limit, resets[i], resetWidth, old) }
}

@Composable
private fun LimitRow(kind: LimitKind, limit: Limit, resets: String, resetWidth: Dp, old: Boolean) =
    Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(kind.label, 13.sp, Modifier.width(46.sp.wide()), color = Palette.muted, maxLines = 1)
        UsageBar(limit.pct, Modifier.weight(1f), limit.expectedPct.takeIf { kind != LimitKind.FiveHour }, old)
        Label(
            "${limit.pct.roundToInt()}%", 13.sp, Modifier.width(48.sp.wide()), FontWeight.Medium,
            if (limit.pct <= 0 || old) Palette.muted else Palette.text, maxLines = 1, align = TextAlign.End, tabular = true,
        )
        Label(resets, 13.sp, Modifier.width(resetWidth + 10.dp), color = Palette.muted, maxLines = 1, align = TextAlign.End, tabular = true)
    }

@Composable
private fun Legend(accounts: List<Account>) = Row(
    Modifier.fillMaxWidth().padding(top = 20.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
) {
    val paced = accounts.any { it.limits.sevenDay?.expectedPct != null || it.limits.fable?.expectedPct != null }
    if (paced) Box(Modifier.size(2.dp, 14.dp).background(Palette.text, CircleShape))
    val ready = accounts.count { it.cloudBackup == CloudBackup.Ready }
    val words = listOfNotNull("Even pace.".takeIf { paced }, "Cloud backup is ready for $ready of ${accounts.size}.".takeIf { ready > 0 })
    if (words.isNotEmpty()) Label(words.joinToString(" "), 13.sp, color = Palette.muted)
}
