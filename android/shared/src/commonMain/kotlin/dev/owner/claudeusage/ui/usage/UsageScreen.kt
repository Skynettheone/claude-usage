package dev.owner.claudeusage.ui.usage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.data.CachedSnapshot
import dev.owner.claudeusage.data.RefreshResult
import dev.owner.claudeusage.domain.Account
import dev.owner.claudeusage.domain.LimitKind
import dev.owner.claudeusage.domain.NextChange
import dev.owner.claudeusage.domain.OrderMode
import dev.owner.claudeusage.domain.Source
import dev.owner.claudeusage.domain.bindingPct
import dev.owner.claudeusage.domain.formatAge
import dev.owner.claudeusage.domain.formatReset
import dev.owner.claudeusage.domain.isStale
import dev.owner.claudeusage.domain.orderAccounts
import dev.owner.claudeusage.domain.tileKey
import dev.owner.claudeusage.ui.components.ListRow
import dev.owner.claudeusage.ui.components.SecondaryButton
import dev.owner.claudeusage.ui.components.UsageMark
import dev.owner.claudeusage.ui.theme.Heading
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette
import kotlinx.datetime.TimeZone
import kotlin.math.roundToInt
import kotlin.time.Instant

/** The first version of board 3: every account with its key number, and how old the data is. */
@Composable
fun UsageScreen(
    cached: CachedSnapshot?,
    refreshing: Boolean,
    lastResult: RefreshResult?,
    onRefresh: () -> Unit,
    onPair: () -> Unit,
    now: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
) = Column(
    Modifier.fillMaxSize().background(Palette.background).windowInsetsPadding(WindowInsets.safeDrawing)
        .verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 48.dp, end = 24.dp, bottom = 32.dp),
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Heading("Claude usage", Modifier.weight(1f))
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Palette.card)
                .clickable(!refreshing, role = Role.Button, onClick = onRefresh)
                .semantics { contentDescription = "Refresh" },
            Alignment.Center,
        ) { Icon(Icons.refresh, 20.dp, if (refreshing) Palette.faint else Palette.text) }
    }
    if (cached != null) Age(cached, refreshing, now)
    problem(lastResult)?.let {
        Label(it, 13.sp, Modifier.padding(top = 16.dp), color = Palette.amberText, lineHeight = 1.5.em)
    }
    Spacer(Modifier.height(24.dp))
    if (cached == null) {
        Label(if (refreshing) "Getting your usage…" else "No usage yet.", 15.sp, color = Palette.muted)
    } else {
        orderAccounts(cached.snapshot.accounts, OrderMode.MostUsable, emptySet(), now).forEach { UsageRow(it, now, zone) }
    }
    if (lastResult == RefreshResult.Unauthorized) {
        Spacer(Modifier.height(24.dp))
        SecondaryButton("Pair again", onPair)
    }
}

private fun problem(result: RefreshResult?) = when (result) {
    RefreshResult.Offline -> "No internet. These are the last numbers."
    RefreshResult.Unreachable -> "Can't reach your Worker. These are the last numbers."
    RefreshResult.Unauthorized -> "Your Worker refused this phone's key."
    RefreshResult.Ok, RefreshResult.NotPaired, null -> null
}

/** Where the newest reading came from, and how old it is. */
@Composable
private fun Age(cached: CachedSnapshot, refreshing: Boolean, now: Instant) {
    val newest = cached.snapshot.accounts.filter { it.fetchedAt != null }.maxByOrNull { it.fetchedAt!! }
    val at = newest?.fetchedAt ?: cached.fetchedLocallyAt
    val cloud = newest?.source == Source.Cloud
    val color = if (isStale(at, now)) Palette.amberText else Palette.muted
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Icon(if (cloud) Icons.cloud else Icons.laptop, 14.dp, color)
        val source = if (cloud) "From cloud backup" else "From laptop"
        Label("$source · ${if (refreshing) "updating…" else formatAge(at, now)}", 13.sp, color = color)
    }
}

@Composable
private fun UsageRow(a: Account, now: Instant, zone: TimeZone) {
    val key = tileKey(a, now)
    ListRow(
        mark = { UsageMark(bindingPct(a)) },
        title = a.alias,
        trailing = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Label(key?.let { "${it.pctLeft.roundToInt()}% left" } ?: "Not known", 15.sp, weight = FontWeight.Medium, maxLines = 1)
                key?.next?.let { next ->
                    val word = when (next) {
                        is NextChange.Resets -> "resets"
                        is NextChange.RunsOut -> "runs out"
                        is NextChange.UsableAgain -> "back"
                    }
                    Label("$word ${formatReset(next.at, now, zone)}", 13.sp, color = Palette.muted, maxLines = 1)
                }
            }
        },
    ) {
        val limits = LimitKind.entries.mapNotNull { k -> a.limits[k]?.let { "${k.label} ${it.pct.roundToInt()}%" } }
        if (limits.isNotEmpty()) Label(limits.joinToString("  "), 13.sp, color = Palette.muted, maxLines = 1)
    }
}
