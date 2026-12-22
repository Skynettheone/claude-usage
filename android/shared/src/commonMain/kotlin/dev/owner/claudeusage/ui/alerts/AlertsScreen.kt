package dev.owner.claudeusage.ui.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.data.HistoryEntry
import dev.owner.claudeusage.domain.Attention
import dev.owner.claudeusage.domain.UsageSnapshot
import dev.owner.claudeusage.domain.attention
import dev.owner.claudeusage.domain.bestAccount
import dev.owner.claudeusage.domain.formatCountdown
import dev.owner.claudeusage.domain.formatMoment
import dev.owner.claudeusage.domain.upcoming
import dev.owner.claudeusage.ui.components.Card
import dev.owner.claudeusage.ui.components.Detail
import dev.owner.claudeusage.ui.components.Group
import dev.owner.claudeusage.ui.components.ListRow
import dev.owner.claudeusage.ui.components.Notice
import dev.owner.claudeusage.ui.components.Page
import dev.owner.claudeusage.ui.components.SectionTitle
import dev.owner.claudeusage.ui.components.Value
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.wording
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

private const val EARLIER = 30

/** Board 5: what needs the owner, what resets soon, and what already happened. */
@Composable
fun AlertsScreen(
    snapshot: UsageSnapshot?,
    events: List<HistoryEntry>,
    onAccount: (alias: String) -> Unit,
    onCloud: () -> Unit,
    now: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
) {
    val needs = snapshot?.let { attention(it, now) }.orEmpty()
    Page(
        "Alerts",
        action = {
            if (needs.isNotEmpty()) {
                Label(if (needs.size == 1) "1 needs you" else "${needs.size} need you", 14.sp, color = Palette.amberText)
            }
        },
    ) {
        if (needs.isEmpty()) {
            Column(Modifier.padding(top = 24.dp)) {
                Notice(Icons.connected, Palette.greenText, "Nothing needs you", "No login is about to expire and no account is running out early.")
            }
        } else {
            val best = bestAccount(snapshot!!.accounts, now)?.alias
            SectionTitle("Needs attention")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                needs.forEach { need ->
                    val words = need.wording(best.takeIf { it != need.alias }, now, zone)
                    Notice(words.icon, words.tint, words.title, words.text) {
                        if (need is Attention.NeedsToken) onCloud() else onAccount(need.alias)
                    }
                }
            }
        }

        val next = snapshot?.let { upcoming(it, now) }.orEmpty()
        if (next.isNotEmpty()) {
            SectionTitle("Coming up")
            Group {
                next.forEach { item ->
                    val freed = item.kind == null
                    ListRow(
                        if (freed) "${item.alias} usable again" else "${item.alias} ${item.kind.label} resets",
                        { Icon(if (freed) Icons.fresh else Icons.clock, 18.dp, if (freed) Palette.greenText else Palette.muted) },
                        onClick = { onAccount(item.alias) },
                        trailing = { Value(formatCountdown(item.at, now)) },
                    ) { Detail(formatMoment(item.at, now, zone)) }
                }
            }
        }

        SectionTitle("Earlier")
        if (events.isEmpty()) {
            Card { Detail("Resets, warnings and backup changes from the last 14 days are listed here.") }
        } else {
            Group {
                events.take(EARLIER).forEach { entry ->
                    val words = entry.event.wording()
                    ListRow(words.title, { Icon(words.icon, 18.dp, words.tint) }) { Detail(formatMoment(entry.at, now, zone)) }
                }
            }
        }
    }
}
