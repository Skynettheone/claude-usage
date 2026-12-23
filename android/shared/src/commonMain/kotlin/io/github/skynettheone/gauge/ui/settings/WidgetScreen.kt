package io.github.skynettheone.gauge.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.data.WidgetLayout
import io.github.skynettheone.gauge.data.WidgetPrefs
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.bestAccount
import io.github.skynettheone.gauge.domain.formatReset
import io.github.skynettheone.gauge.domain.glance
import io.github.skynettheone.gauge.domain.orderAccounts
import io.github.skynettheone.gauge.ui.components.Card
import io.github.skynettheone.gauge.ui.components.CardShape
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.components.SliderRow
import io.github.skynettheone.gauge.ui.components.SwitchRow
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Motion
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.theme.WidgetLook
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** How the widget looks and which accounts it shows. */
@Composable
fun WidgetScreen(
    accounts: List<Account>,
    prefs: WidgetPrefs,
    onChange: ((WidgetPrefs) -> WidgetPrefs) -> Unit,
    now: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
) = Page("Widget") {
    // Follows a finger on a slider; it's saved on release.
    var draft by remember(prefs) { mutableStateOf(prefs) }
    val save = { onChange { it.copy(opacity = draft.opacity, textSize = draft.textSize) } }
    Preview(accounts, draft, now, zone)

    SectionTitle("Look")
    Group {
        SliderRow("Background opacity", draft.opacity, 0..100, 5, { draft = draft.copy(opacity = it) }, save)
        SliderRow("Text size", draft.textSize, 85..130, 5, { draft = draft.copy(textSize = it) }, save)
        SwitchRow("Title and time", "Tap the time on the widget to refresh", Icons.clock, prefs.showHeader) { on -> onChange { it.copy(showHeader = on) } }
        SwitchRow("Best account", "Highlighted before the others", Icons.connected, prefs.showBest) { on -> onChange { it.copy(showBest = on) } }
    }

    SectionTitle("Layout")
    Choices(
        listOf("Fits its size" to "Shows more as you make it bigger", "Tiles" to "One number per account", "Every limit" to "5h, 7d and Fable for each account"),
        prefs.layout.ordinal,
    ) { i -> onChange { it.copy(layout = WidgetLayout.entries[i]) } }

    SectionTitle("Accounts")
    if (accounts.isEmpty()) {
        Card { Detail("Accounts added in cswap on the laptop appear here.") }
    } else {
        Shown(orderAccounts(accounts, prefs.mode, emptySet(), now).map { it.alias }, prefs.hidden, onChange)
        Label(
            "Switched-off accounts stay in the app. New ones from cswap appear here switched on.",
            13.sp, Modifier.padding(top = 10.dp), color = Palette.muted, lineHeight = 1.5.em,
        )
    }
}

private val Wallpaper = Brush.linearGradient(listOf(Color(0xFF33557F), Color(0xFF7C5480), Color(0xFFC08455)))

/** A small widget over a made-up wallpaper, so the sliders show what they do. */
@Composable
private fun Preview(accounts: List<Account>, prefs: WidgetPrefs, now: Instant, zone: TimeZone) = Box(
    Modifier.clearAndSetSemantics { contentDescription = "Preview" }.padding(top = 20.dp).fillMaxWidth().background(Wallpaper, CardShape).padding(horizontal = 18.dp, vertical = 22.dp),
) {
    val k = prefs.textSize / 100f
    val shown = orderAccounts(accounts, prefs.mode, prefs.hidden, now)
    val best = bestAccount(shown, now).takeIf { prefs.showBest }
    Column(Modifier.fillMaxWidth().background(WidgetLook.card(prefs.opacity), RoundedCornerShape(24.dp)).padding(14.dp)) {
        if (prefs.showHeader) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                Icon(Icons.spark, 15.dp, Palette.spark)
                Label("Claude Usage", 14.sp * k, Modifier.weight(1f), FontWeight.SemiBold, maxLines = 1)
                accounts.mapNotNull { it.fetchedAt }.maxOrNull()?.let { Label(formatReset(it, it, zone), 11.5.sp * k, color = WidgetLook.quiet) }
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            if (best != null) {
                val g = glance(best, prefs.showUsed, now, zone)
                Column(
                    Modifier.fillMaxHeight().background(WidgetLook.best(prefs.opacity), RoundedCornerShape(16.dp)).padding(horizontal = 13.dp, vertical = 10.dp),
                    Arrangement.SpaceBetween,
                ) {
                    Label("Best now", 11.5.sp * k, color = Palette.greenNote)
                    Label(g.number, 24.sp * k, weight = FontWeight.Bold, color = Palette.greenText)
                    Label(g.alias, 11.5.sp * k, color = Palette.greenNote, maxLines = 1)
                }
            }
            Column(Modifier.weight(1f).padding(vertical = 2.dp), Arrangement.spacedBy(9.dp)) {
                if (shown.isEmpty()) Label("Every account is switched off", 13.sp * k, color = WidgetLook.quiet)
                shown.filter { it != best }.take(3).forEach {
                    val g = glance(it, prefs.showUsed, now, zone)
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(Palette.bar(g.level), CircleShape))
                        Label(g.alias, 12.5.sp * k, Modifier.weight(1f), FontWeight.Medium, maxLines = 1)
                        Label(g.short, 11.5.sp * k, color = WidgetLook.quiet, maxLines = 1)
                        Label(g.number, 13.sp * k, weight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Choices(options: List<Pair<String, String>>, chosen: Int, onChoose: (Int) -> Unit) =
    Group(Modifier.selectableGroup()) {
        options.forEachIndexed { i, (title, detail) ->
            ListRow(
                title,
                modifier = Modifier.selectable(i == chosen, null, null, role = Role.RadioButton) { onChoose(i) },
                trailing = { ChoiceMark(i == chosen) },
            ) { Detail(detail) }
        }
    }

/** Which accounts the widget shows, in the order it shows them. */
@Composable
private fun Shown(aliases: List<String>, hidden: Set<String>, onChange: ((WidgetPrefs) -> WidgetPrefs) -> Unit) = Group {
    aliases.forEach { alias ->
        val shown = alias !in hidden
        ListRow(
            alias,
            { Checkbox(shown) },
            if (shown) Palette.text else Palette.muted,
            Modifier.toggleable(shown, null, null, role = Role.Checkbox) { on ->
                onChange { it.copy(hidden = if (on) it.hidden - alias else it.hidden + alias) }
            },
        )
    }
}

private val BoxShape = RoundedCornerShape(6.dp)

@Composable
private fun Checkbox(on: Boolean) {
    val at by animateFloatAsState(if (on) 1f else 0f, Motion.glide())
    Box(
        Modifier.size(20.dp).border(1.5.dp, if (on) Palette.text else Palette.faint, BoxShape)
            .graphicsLayer { alpha = at }.background(Palette.text, BoxShape),
        Alignment.Center,
    ) { Icon(Icons.check, 14.dp, Palette.background, Modifier.graphicsLayer { scaleX = at; scaleY = at }) }
}
