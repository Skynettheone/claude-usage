package dev.owner.claudeusage.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.owner.claudeusage.data.WidgetLayout
import dev.owner.claudeusage.data.WidgetPrefs
import dev.owner.claudeusage.domain.Account
import dev.owner.claudeusage.domain.bestAccount
import dev.owner.claudeusage.domain.formatReset
import dev.owner.claudeusage.domain.glance
import dev.owner.claudeusage.domain.orderAccounts
import dev.owner.claudeusage.ui.components.Card
import dev.owner.claudeusage.ui.components.CardShape
import dev.owner.claudeusage.ui.components.Detail
import dev.owner.claudeusage.ui.components.Group
import dev.owner.claudeusage.ui.components.ListRow
import dev.owner.claudeusage.ui.components.Page
import dev.owner.claudeusage.ui.components.SectionTitle
import dev.owner.claudeusage.ui.components.SliderRow
import dev.owner.claudeusage.ui.components.SwitchRow
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Motion
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.theme.WidgetLook
import kotlin.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/** Board 8: how the widgets look, which accounts they show, and in what order. */
@Composable
fun WidgetScreen(
    accounts: List<Account>,
    prefs: WidgetPrefs,
    onChange: ((WidgetPrefs) -> WidgetPrefs) -> Unit,
    now: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
) = Page("Widget settings") {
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

    SectionTitle("Accounts") { if (accounts.size > 1) Label("Drag to reorder", 13.sp, color = Palette.muted) }
    if (accounts.isEmpty()) {
        Card { Detail("Accounts added in cswap on the laptop appear here.") }
    } else {
        Accounts(orderAccounts(accounts, prefs.mode, emptySet(), now).map { it.alias }, prefs, onChange)
        Label(
            "Switched-off accounts leave the widgets but stay in the app. New ones from cswap appear here switched on.",
            13.sp, Modifier.padding(top = 10.dp), color = Palette.muted, lineHeight = 1.5.em,
        )
    }

    SectionTitle("Order") { Label("In the app too", 13.sp, color = Palette.muted) }
    Choices(
        listOf("Most usable first" to "Moves as usage changes", "My order" to "As dragged above"),
        if (prefs.ownOrder) 1 else 0,
    ) { i -> onChange { it.copy(ownOrder = i == 1) } }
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
                Label("Claude usage", 14.sp * k, Modifier.weight(1f), FontWeight.SemiBold, maxLines = 1)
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
private fun Choices(options: List<Pair<String, String>>, chosen: Int, onChoose: (Int) -> Unit) =
    Group(Modifier.selectableGroup()) {
        options.forEachIndexed { i, (title, detail) ->
            ListRow(
                title,
                modifier = Modifier.selectable(i == chosen, role = Role.RadioButton) { onChoose(i) },
                trailing = { ChoiceMark(i == chosen) },
            ) { Detail(detail) }
        }
    }

/** Dragging a handle switches to the owner's own order. */
@Composable
private fun Accounts(aliases: List<String>, prefs: WidgetPrefs, onChange: ((WidgetPrefs) -> WidgetPrefs) -> Unit) {
    // While dragging, the list follows the finger; it's saved on release.
    var draft by remember { mutableStateOf<List<String>?>(null) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(1) }
    val order by rememberUpdatedState(draft ?: aliases)
    val scope = rememberCoroutineScope()
    var settling by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(aliases) {
        // The saved order has arrived; the dropped row may still be gliding into place.
        snapshotFlow { dragged }.first { it == null }
        draft = null
    }

    fun save(list: List<String>) = onChange { it.copy(order = list, ownOrder = true) }

    fun moved(alias: String, by: Int): List<String> {
        val from = order.indexOf(alias)
        val to = (from + by).coerceIn(order.indices)
        return order.toMutableList().apply { add(to, removeAt(from)) }
    }

    Group {
        order.forEachIndexed { i, alias ->
            key(alias) {
                val lifted = dragged == alias
                val shown = alias !in prefs.hidden
                val place by animateFloatAsState(i.toFloat(), Motion.glide())
                val lift by animateColorAsState(if (lifted) Palette.raised else Palette.raised.copy(alpha = 0f))
                ListRow(
                    alias,
                    { Checkbox(shown) },
                    if (shown) Palette.text else Palette.muted,
                    Modifier.onSizeChanged { rowHeight = it.height }.zIndex(if (lifted) 1f else 0f)
                        // A row that changes places glides there from its old one.
                        .graphicsLayer { translationY = if (lifted) offset else (place - i) * rowHeight }
                        .drawBehind { drawRect(lift) }
                        .toggleable(shown, role = Role.Checkbox) { on ->
                            onChange { it.copy(hidden = if (on) it.hidden - alias else it.hidden + alias) }
                        }
                        .semantics {
                            customActions = listOfNotNull(
                                CustomAccessibilityAction("Move up") { save(moved(alias, -1)); true }.takeIf { i > 0 },
                                CustomAccessibilityAction("Move down") { save(moved(alias, 1)); true }.takeIf { i < order.lastIndex },
                            )
                        },
                    trailing = if (order.size < 2) null else {
                        {
                            Box(
                                // Laid out as small as the dots, but a thumb can grab the whole end of the row.
                                Modifier.size(20.dp).offset(x = 5.dp).requiredSize(48.dp)
                                    .pointerInput(alias) {
                                        val finish = {
                                            draft?.let(::save)
                                            settling = scope.launch {
                                                animate(offset, 0f, animationSpec = Motion.glide()) { value, _ -> offset = value }
                                                dragged = null
                                            }
                                        }
                                        detectVerticalDragGestures(
                                            onDragStart = { settling?.cancel(); dragged = alias; offset = 0f; draft = order },
                                            onDragEnd = finish,
                                            onDragCancel = finish,
                                        ) { change, dy ->
                                            change.consume()
                                            offset += dy
                                            val at = order.indexOf(alias)
                                            val step = when {
                                                offset > rowHeight / 2f && at < order.lastIndex -> 1
                                                offset < -rowHeight / 2f && at > 0 -> -1
                                                else -> 0
                                            }
                                            if (step != 0) {
                                                draft = moved(alias, step)
                                                offset -= step * rowHeight
                                            }
                                        }
                                    },
                                Alignment.Center,
                            ) { Icon(Icons.grip, 20.dp, Palette.muted) }
                        }
                    },
                )
            }
        }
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
