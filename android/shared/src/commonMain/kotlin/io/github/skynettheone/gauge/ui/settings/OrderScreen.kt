package io.github.skynettheone.gauge.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.skynettheone.gauge.data.WidgetPrefs
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.orderAccounts
import io.github.skynettheone.gauge.ui.components.Card
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Motion
import io.github.skynettheone.gauge.ui.theme.Palette
import kotlin.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The order of the accounts, on Usage and in the widget alike. */
@Composable
fun OrderScreen(accounts: List<Account>, prefs: WidgetPrefs, onChange: ((WidgetPrefs) -> WidgetPrefs) -> Unit, now: Instant) = Page(
    "Account order",
    below = { Label("On the Usage screen and in the widget.", 15.sp, Modifier.padding(top = 4.dp), color = Palette.muted) },
) {
    SectionTitle("Sort by")
    Choices(
        listOf("Most usable first" to "Moves as usage changes", "My order" to "As dragged below"),
        if (prefs.ownOrder) 1 else 0,
    ) { i -> onChange { it.copy(ownOrder = i == 1) } }

    SectionTitle("Accounts") { if (accounts.size > 1) Label("Drag to reorder", 13.sp, color = Palette.muted) }
    if (accounts.isEmpty()) Card { Detail("Accounts added in cswap on the laptop appear here.") }
    else Draggable(orderAccounts(accounts, prefs.mode, emptySet(), now).map { it.alias }, onChange)
}

/** Dragging a handle switches to the user's own order. */
@Composable
private fun Draggable(aliases: List<String>, onChange: ((WidgetPrefs) -> WidgetPrefs) -> Unit) {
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
                val place by animateFloatAsState(i.toFloat(), Motion.glide())
                val lift by animateColorAsState(if (lifted) Palette.raised else Palette.raised.copy(alpha = 0f))
                ListRow(
                    alias,
                    modifier = Modifier.onSizeChanged { rowHeight = it.height }.zIndex(if (lifted) 1f else 0f)
                        // A row that changes places glides there from its old one.
                        .graphicsLayer { translationY = if (lifted) offset else (place - i) * rowHeight }
                        .drawBehind { drawRect(lift) }
                        .semantics(mergeDescendants = true) {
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
