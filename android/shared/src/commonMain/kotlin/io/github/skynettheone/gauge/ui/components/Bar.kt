package io.github.skynettheone.gauge.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.ui.Toast
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Motion
import io.github.skynettheone.gauge.ui.theme.Palette
import io.ktor.client.request.get
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** The three tabs of the navigation bar. */
enum class Tab(val label: String) { Usage("Usage"), Alerts("Alerts"), Settings("Settings") }

/** Something the open page can do. [turning] spins its icon while it works, and [on] lights it when it is a switch. */
class BarAction(
    val icon: ImageVector,
    val label: String,
    val enabled: Boolean = true,
    val color: Color = Palette.text,
    val turning: Boolean = false,
    val on: Boolean = false,
    val onClick: () -> Unit,
)

/** What the bar holds: the tabs, or on a page inside one of them, the way back and the main thing to do there. */
sealed interface Bar {
    data class Tabs(val current: Tab, val alert: Boolean) : Bar

    /** [page] tells one page's actions from another's. */
    class Actions(val page: String, val actions: List<BarAction>) : Bar
}

private val BarHeight = 52.dp
private val BarInset = 5.dp

private fun Modifier.barSurface() =
    shadow(24.dp, CircleShape).clip(CircleShape).background(Palette.navBar).border(1.dp, Palette.navEdge, CircleShape)

/** The floating bar of every page. It stays in place and changes what it holds. [above] floats over it. */
@Composable
fun BottomBar(
    bar: Bar,
    onTab: (Tab) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    above: @Composable () -> Unit = {},
) = Column(
    // Content fades out under the bar instead of being cut by it.
    modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Palette.background.copy(alpha = 0f), Palette.background)))
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        .padding(top = 28.dp, bottom = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    above()
    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            bar is Bar.Actions,
            enter = expandHorizontally(Motion.glide(), Alignment.End, clip = false) + scaleIn(Motion.glide(), 0.6f) + fadeIn(tween(160)),
            exit = shrinkHorizontally(Motion.glide(), Alignment.End, clip = false) + scaleOut(Motion.glide(), 0.6f) + fadeOut(tween(100)),
        ) {
            Box(
                Modifier.padding(end = 8.dp).barSurface().size(BarHeight + BarInset * 2)
                    .clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                Alignment.Center,
            ) { Icon(Icons.chevronLeft, 22.dp, Palette.text) }
        }
        AnimatedVisibility(bar !is Bar.Actions || bar.actions.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.barSurface().padding(BarInset)) {
                AnimatedContent(
                    bar,
                    transitionSpec = {
                        (fadeIn(tween(200, 60)) + scaleIn(tween(260, 0, Motion.ease), 0.94f)) togetherWith fadeOut(tween(90)) using
                            SizeTransform(clip = false) { _, _ -> Motion.glide() }
                    },
                    contentAlignment = Alignment.Center,
                    contentKey = { (it as? Bar.Actions)?.page },
                ) {
                    when (it) {
                        is Bar.Tabs -> Tabs(it, onTab)
                        is Bar.Actions -> Actions(it.actions)
                    }
                }
            }
        }
    }
}

/** The lit pill is the only highlight: it glides to a tab as soon as a finger is on it. */
@Composable
private fun Tabs(bar: Bar.Tabs, onTab: (Tab) -> Unit) {
    val touches = remember { Tab.entries.map { MutableInteractionSource() } }
    val touched = Tab.entries.filter { touches[it.ordinal].collectIsPressedAsState().value }
    val lit = touched.firstOrNull() ?: bar.current
    val at by animateFloatAsState(lit.ordinal.toFloat(), Motion.glide())
    val dot by animateFloatAsState(if (bar.alert) 1f else 0f, Motion.glide())
    Row(
        // Every tab is as wide as the widest, so the pill only has to slide.
        Modifier.selectableGroup().width(IntrinsicSize.Max).drawBehind {
            val gap = 2.dp.toPx()
            val wide = (size.width - gap * (Tab.entries.size - 1)) / Tab.entries.size
            drawRoundRect(Palette.lit, Offset(at * (wide + gap), 0f), Size(wide, size.height), CornerRadius(size.height / 2))
        },
        Arrangement.spacedBy(2.dp),
    ) {
        for (tab in Tab.entries) {
            val color by animateColorAsState(if (tab == lit) Palette.text else Palette.muted)
            val alert = tab == Tab.Alerts && bar.alert
            Item(
                tab.label, color,
                Modifier.weight(1f).widthIn(min = 92.dp)
                    .selectable(tab == bar.current, touches[tab.ordinal], null, role = Role.Tab, onClick = { onTab(tab) })
                    .then(if (alert) Modifier.semantics { contentDescription = "Something needs attention" } else Modifier),
            ) {
                Box {
                    Icon(tab.icon, 20.dp, color)
                    if (tab == Tab.Alerts) {
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(3.dp, (-1).dp).size(7.dp)
                                .graphicsLayer { scaleX = dot; scaleY = dot }.background(Palette.amberText, CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Actions(actions: List<BarAction>) = Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    for (action in actions) {
        val color by animateColorAsState(if (action.enabled) action.color else Palette.faint)
        val fill by animateColorAsState(if (action.on) Palette.lit else Palette.lit.copy(alpha = 0f))
        val turn = rememberTurn(action.turning)
        val touch = Modifier.clip(CircleShape).drawBehind { drawRect(fill) }
        // On one line, so it reads as a button and not as another tab.
        Row(
            touch.then(if (action.on) Modifier.semantics { stateDescription = "On" } else Modifier)
                .clickable(action.enabled && !action.turning, role = Role.Button, onClick = action.onClick)
                .heightIn(min = BarHeight).padding(horizontal = 20.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Icon(action.icon, 18.dp, color, Modifier.graphicsLayer { rotationZ = turn.value })
            Label(action.label, 14.sp, weight = FontWeight.Medium, color = color, maxLines = 1)
        }
    }
}

@Composable
private fun Item(label: String, color: Color, modifier: Modifier, icon: @Composable () -> Unit) = Column(
    modifier.heightIn(min = BarHeight).padding(horizontal = 12.dp, vertical = 7.dp),
    Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    icon()
    Label(label, 11.sp, weight = FontWeight.Medium, color = color, maxLines = 1)
}

private val Tab.icon: ImageVector
    get() = when (this) {
        Tab.Usage -> Icons.gauge
        Tab.Alerts -> Icons.bell
        Tab.Settings -> Icons.settings
    }

/** The angle of an icon that turns while [turning], and finishes the turn it is on instead of snapping upright. */
@Composable
fun rememberTurn(turning: Boolean): State<Float> {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(turning) {
        if (turning) {
            angle.snapTo(0f)
            angle.animateTo(360f, infiniteRepeatable(tween(900, easing = LinearEasing)))
        } else if (angle.value > 0f) {
            angle.animateTo(360f, tween(450, easing = LinearOutSlowInEasing))
            angle.snapTo(0f)
        }
    }
    return angle.asState()
}

/** What just happened, and the way to take it back. */
@Composable
fun ToastLine(toast: Toast?, onDone: (Toast) -> Unit) {
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(5.seconds)
            onDone(toast)
        }
    }
    AnimatedContent(
        toast,
        transitionSpec = {
            (fadeIn(tween(180)) + slideInVertically(Motion.glide()) { it / 2 }) togetherWith fadeOut(tween(120)) using
                SizeTransform(clip = false) { _, _ -> Motion.glide() }
        },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (it != null) Row(
            Modifier.padding(bottom = 10.dp).barSurface().heightIn(min = 44.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(it.text, 14.sp, Modifier.padding(start = 18.dp, end = if (it.undo == null) 18.dp else 4.dp), maxLines = 1)
            if (it.undo != null) Label(
                "Undo", 14.sp,
                Modifier.clip(CircleShape).clickable(role = Role.Button) { it.undo.invoke(); onDone(it) }
                    .padding(start = 12.dp, end = 18.dp, top = 12.dp, bottom = 12.dp),
                FontWeight.SemiBold, Palette.blueText,
            )
        }
    }
}
