package dev.owner.claudeusage.ui.usage

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.data.CachedSnapshot
import dev.owner.claudeusage.data.RefreshResult
import dev.owner.claudeusage.domain.Account
import dev.owner.claudeusage.domain.Attention
import dev.owner.claudeusage.domain.CloudBackup
import dev.owner.claudeusage.domain.Limit
import dev.owner.claudeusage.domain.LimitKind
import dev.owner.claudeusage.domain.NextChange
import dev.owner.claudeusage.domain.OrderMode
import dev.owner.claudeusage.domain.Source
import dev.owner.claudeusage.domain.attention
import dev.owner.claudeusage.domain.bestAccount
import dev.owner.claudeusage.domain.bindingPct
import dev.owner.claudeusage.domain.formatAge
import dev.owner.claudeusage.domain.formatCountdown
import dev.owner.claudeusage.domain.formatMoment
import dev.owner.claudeusage.domain.formatReset
import dev.owner.claudeusage.domain.formatSpan
import dev.owner.claudeusage.domain.isStale
import dev.owner.claudeusage.domain.laptopOffFor
import dev.owner.claudeusage.domain.laptopOffId
import dev.owner.claudeusage.domain.nextToFree
import dev.owner.claudeusage.domain.orderAccounts
import dev.owner.claudeusage.domain.tileKey
import dev.owner.claudeusage.ui.components.Card
import dev.owner.claudeusage.ui.components.Command
import dev.owner.claudeusage.ui.components.Detail
import dev.owner.claudeusage.ui.components.IconButton
import dev.owner.claudeusage.ui.components.Notice
import dev.owner.claudeusage.ui.components.Page
import dev.owner.claudeusage.ui.components.PullToRefresh
import dev.owner.claudeusage.ui.components.SectionTitle
import dev.owner.claudeusage.ui.components.UsageBar
import dev.owner.claudeusage.ui.components.UsageMark
import dev.owner.claudeusage.ui.components.wide
import dev.owner.claudeusage.ui.note
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.theme.Reveal
import dev.owner.claudeusage.ui.wording
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** Where a tap on the Usage screen leads. */
class UsageActions(
    val refresh: () -> Unit = {},
    val pair: () -> Unit = {},
    val account: (alias: String) -> Unit = {},
    val alerts: () -> Unit = {},
    val cloud: () -> Unit = {},
    val dismiss: (id: String) -> Unit = {},
    val dismissProblem: () -> Unit = {},
)

/** Boards 3, 9 and 10: every account and limit, and anything wrong at the top until it is swiped away. */
@Composable
fun UsageScreen(
    cached: CachedSnapshot?,
    refreshing: Boolean,
    lastResult: RefreshResult?,
    actions: UsageActions,
    now: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
    dismissed: Set<String> = emptySet(),
) = PullToRefresh(actions.refresh) {
    Page(
        "Claude usage",
        action = { RefreshButton(refreshing, actions.refresh) },
        below = { if (cached != null) Age(cached, refreshing, now) },
    ) {
        val snapshot = cached?.snapshot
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
                        Notice(
                            Icons.laptop, Palette.blueText, "Laptop off for ${formatSpan(it)}",
                            if (snapshot.accounts.any { a -> a.source == Source.Cloud }) "The cloud is checking your accounts instead."
                            else "No account has cloud backup, so these are the last laptop numbers.",
                            onSwipe = { actions.dismiss(laptopOffId(snapshot)) },
                        )
                    }
                }
                Box(gap) { BestNow(snapshot.accounts, now, zone, actions.account) }
                // An account that runs out early says so on its own card below.
                val needs = attention(snapshot, now).filter { it !is Attention.RunsOut && it.id !in dismissed }
                Reveal(needs.ifEmpty { null }) { Box(gap) { NeedsYou(it, now, zone, actions) } }
            }
        }
        if (snapshot != null && snapshot.accounts.isNotEmpty()) {
            SectionTitle("Accounts") { Label("Most usable first", 13.sp, color = Palette.muted) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                orderAccounts(snapshot.accounts, OrderMode.MostUsable, emptySet(), now).forEach {
                    // Keeps each account's gauges its own when the order changes.
                    key(it.alias) { AccountCard(it, off != null, now, zone, { actions.account(it.alias) }, actions.cloud) }
                }
            }
            Legend(snapshot.accounts)
        }
    }
}

@Composable
private fun RefreshButton(refreshing: Boolean, onRefresh: () -> Unit) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(refreshing) {
        if (refreshing) {
            angle.snapTo(0f)
            angle.animateTo(360f, infiniteRepeatable(tween(900, easing = LinearEasing)))
        } else if (angle.value > 0f) {
            // Finishes the turn it is on instead of snapping upright.
            angle.animateTo(360f, tween(450, easing = LinearOutSlowInEasing))
            angle.snapTo(0f)
        }
    }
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
private fun BestNow(accounts: List<Account>, now: Instant, zone: TimeZone, onOpen: (String) -> Unit) {
    val best = bestAccount(accounts, now)
    if (best != null) {
        val key = tileKey(best, now)!!
        Card(fill = Palette.greenCard, edge = Palette.greenEdge, onClick = { onOpen(best.alias) }) {
            Headline(
                "Best now", best.alias, "${key.pctLeft.roundToInt()}%",
                "left of ${key.kind.label}" + (key.next as? NextChange.Resets)?.let {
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

/** The first thing that needs the owner, and how many more there are. Swiping it away brings the next one. */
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
        onSwipe = { actions.dismiss(first.id) },
    )
}

@Composable
private fun AccountCard(a: Account, laptopOff: Boolean, now: Instant, zone: TimeZone, onOpen: () -> Unit, onCloud: () -> Unit) {
    val old = laptopOff && a.source == Source.Laptop && a.cloudBackup != CloudBackup.Ready
    Card(onClick = onOpen) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                UsageMark(bindingPct(a), old)
                val color = if (old) Palette.muted else Palette.text
                Label(a.alias, 16.sp, Modifier.weight(1f, fill = false), FontWeight.SemiBold, color, maxLines = 1)
                if (a.plan != null) Label(a.plan, 13.sp, color = Palette.muted, maxLines = 1)
            }
            Standing(a, old, now, zone)
        }
        Spacer(Modifier.height(10.dp))
        LimitRows(a, old, now, zone)
        note(a, laptopOff, now)?.let { note ->
            val opens = if (note.opensCloud) Modifier.clickable(role = Role.Button, onClick = onCloud).heightIn(min = 40.dp) else Modifier
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).then(opens), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Label(note.text, 13.sp, Modifier.weight(1f), color = note.color)
                if (note.opensCloud) Icon(Icons.chevronRight, 16.dp, note.color)
            }
        }
    }
}

/** The one thing to know about an account, opposite its name. */
@Composable
private fun Standing(a: Account, old: Boolean, now: Instant, zone: TimeZone) {
    val key = tileKey(a, now)
    val next = key?.next
    val (text, color) = when {
        old -> (a.fetchedAt?.let { "${formatSpan(now - it)} old" } ?: "Old") to Palette.amberText
        key == null -> "Not known" to Palette.muted
        next is NextChange.UsableAgain ->
            (if (next.at <= now) "Probably back" else "Back ${formatReset(next.at, now, zone)}") to Palette.redText
        next is NextChange.RunsOut && next.at > now -> "Out ~${formatReset(next.at, now, zone)}" to Palette.amberText
        key.pctLeft <= 10 -> "${key.pctLeft.roundToInt()}% left" to Palette.redText
        else -> "${key.pctLeft.roundToInt()}% left" to Palette.muted
    }
    Label(text, 14.sp, weight = FontWeight.Medium, color = color, maxLines = 1, tabular = true)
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
    Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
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
    val pace = if (paced) "Even pace. " else ""
    Label("${pace}Cloud backup is ready for $ready of ${accounts.size}.", 13.sp, color = Palette.muted)
}
