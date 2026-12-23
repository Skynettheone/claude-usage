package io.github.skynettheone.gauge.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.data.LogEntry
import io.github.skynettheone.gauge.data.LogKind
import io.github.skynettheone.gauge.domain.formatClock
import io.github.skynettheone.gauge.domain.formatMoment
import io.github.skynettheone.gauge.ui.components.Card
import io.github.skynettheone.gauge.ui.components.Notice
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SecondaryButton
import io.github.skynettheone.gauge.ui.components.wide
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.theme.codeStyle
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

private const val AT_ONCE = 100

private val Size = 12.sp
private val Leading = 1.5.em

/** Developer settings: everything this app did on this phone, newest first, one line each as a terminal would print it. */
@Composable
fun LogScreen(entries: List<LogEntry>, now: Instant, zone: TimeZone = TimeZone.currentSystemDefault()) = Page(
    "Activity log",
    below = { Label("Kept on this phone, without your link, key or logins.", 13.sp, Modifier.padding(top = 4.dp), color = Palette.muted) },
) {
    var shown by rememberSaveable { mutableIntStateOf(AT_ONCE) }
    if (entries.isEmpty()) {
        Column(Modifier.padding(top = 24.dp)) {
            Notice(Icons.log, Palette.muted, "Nothing yet", "Refreshes, notifications, dismissed alerts and changed settings show up here.")
        }
    }
    entries.take(shown).groupBy { formatMoment(it.at, now, zone).substringBefore(", ") }.forEach { (day, lines) ->
        Label(day, 12.sp, Modifier.padding(top = 24.dp, bottom = 8.dp), color = Palette.muted)
        Card(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) { lines.forEach { Line(it, zone) } }
    }
    if (entries.size > shown) {
        Box(Modifier.padding(top = 16.dp)) { SecondaryButton("Show older", { shown += AT_ONCE }) }
    }
}

@Composable
private fun Line(entry: LogEntry, zone: TimeZone) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(10.dp)) {
    val (tag, color) = entry.kind.tag
    BasicText(formatClock(entry.at, zone), Modifier.width(59.sp.wide()), codeStyle(Size, Palette.faint, Leading), maxLines = 1)
    BasicText(tag, Modifier.width(52.sp.wide()), codeStyle(Size, color, Leading), maxLines = 1)
    val words = buildAnnotatedString {
        // The tag already says it was a refresh.
        val refresh = entry.kind == LogKind.Refresh
        if (!refresh) append(entry.title)
        if (!refresh && entry.detail.isNotEmpty()) append(", ")
        withStyle(SpanStyle(if (refresh) Palette.soft else Palette.muted)) { append(if (refresh) entry.detail else entry.detail.replaceFirstChar(Char::lowercase)) }
    }
    BasicText(words, Modifier.weight(1f), codeStyle(Size, Palette.text, Leading))
}

private val LogKind.tag
    get() = when (this) {
        LogKind.Refresh -> "refresh" to Palette.greenText
        LogKind.Failure -> "error" to Palette.redText
        LogKind.Alert -> "alert" to Palette.amberText
        LogKind.Notification -> "notify" to Palette.blueText
        LogKind.Connection -> "link" to Palette.blueText
        LogKind.Setting -> "setting" to Palette.muted
    }
