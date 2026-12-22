package dev.owner.claudeusage.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.owner.claudeusage.data.WidgetPrefs
import dev.owner.claudeusage.domain.Account
import dev.owner.claudeusage.domain.orderAccounts
import dev.owner.claudeusage.ui.components.Card
import dev.owner.claudeusage.ui.components.Detail
import dev.owner.claudeusage.ui.components.Group
import dev.owner.claudeusage.ui.components.ListRow
import dev.owner.claudeusage.ui.components.Page
import dev.owner.claudeusage.ui.components.SectionTitle
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette
import kotlin.time.Instant

/** Board 8: which accounts the widgets show, in what order, and on what background. */
@Composable
fun WidgetScreen(
    accounts: List<Account>,
    prefs: WidgetPrefs,
    onChange: ((WidgetPrefs) -> WidgetPrefs) -> Unit,
    onBack: () -> Unit,
    now: Instant,
) = Page("Widget settings", onBack) {
    SectionTitle("Accounts") { if (accounts.size > 1) Label("Drag to reorder", 13.sp, color = Palette.muted) }
    if (accounts.isEmpty()) {
        Card { Detail("Accounts added in cswap on the laptop appear here.") }
    } else {
        Accounts(orderAccounts(accounts, prefs.mode, emptySet(), now).map { it.alias }, prefs, onChange)
        Label(
            "Accounts added in cswap appear here switched on. Removed ones disappear.",
            13.sp, Modifier.padding(top = 10.dp), color = Palette.muted, lineHeight = 1.5.em,
        )
    }

    SectionTitle("Order")
    Choices(
        listOf("Most usable first" to "Moves as usage changes", "My order" to "As dragged above"),
        if (prefs.ownOrder) 1 else 0,
    ) { i -> onChange { it.copy(ownOrder = i == 1) } }

    SectionTitle("Background")
    Choices(
        listOf("Solid" to "Dark card", "See-through" to "Shows the wallpaper"),
        if (prefs.seeThrough) 1 else 0,
    ) { i -> onChange { it.copy(seeThrough = i == 1) } }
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
                ListRow(
                    alias,
                    { Checkbox(shown) },
                    if (shown) Palette.text else Palette.muted,
                    Modifier.onSizeChanged { rowHeight = it.height }.zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) offset else 0f }
                        .then(if (lifted) Modifier.background(Palette.raised) else Modifier)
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
                                            dragged = null
                                            draft = null
                                        }
                                        detectVerticalDragGestures(
                                            onDragStart = { dragged = alias; offset = 0f; draft = order },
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
private fun Checkbox(on: Boolean) = Box(
    if (on) Modifier.size(20.dp).background(Palette.text, BoxShape) else Modifier.size(20.dp).border(1.5.dp, Palette.faint, BoxShape),
    Alignment.Center,
) { if (on) Icon(Icons.check, 14.dp, Palette.background) }
