package io.github.skynettheone.gauge.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Motion
import io.github.skynettheone.gauge.ui.theme.PageEdge
import io.github.skynettheone.gauge.ui.theme.Palette
import kotlinx.coroutines.launch

private const val FAR_ENOUGH = 0.35f

/**
 * Lets [content] be pushed off to the left, like a mail in Gmail: what will happen shows behind it, and lights up once
 * letting go would do it. [content] puts the modifier on its card. Calls [onGone] when the card has left.
 */
@Composable
fun SwipeToDismiss(onGone: () -> Unit, content: @Composable (Modifier) -> Unit) {
    val scope = rememberCoroutineScope()
    val gone by rememberUpdatedState(onGone)
    val haptics = LocalHapticFeedback.current
    val x = remember { Animatable(0f) }
    var wide by remember { mutableIntStateOf(1) }
    val flick = with(LocalDensity.current) { 600.dp.toPx() }
    val edge = with(LocalDensity.current) { PageEdge.toPx() }
    val moved by remember { derivedStateOf { x.value < 0f } }
    val armed by remember { derivedStateOf { -x.value > wide * FAR_ENOUGH } }

    fun leave() = scope.launch {
        x.animateTo(-(wide + edge), tween(240, easing = Motion.ease))
        gone()
    }

    Box(Modifier.onSizeChanged { wide = it.width.coerceAtLeast(1) }) {
        if (moved) Behind(armed, Modifier.matchParentSize()) { (-x.value / (wide * 0.2f)).coerceIn(0f, 1f) }
        content(
            Modifier.graphicsLayer { translationX = x.value }
                .draggable(
                    rememberDraggableState {
                        val before = armed
                        // Only to the left: pushing right just holds the card where it was.
                        scope.launch {
                            x.snapTo((x.value + it).coerceAtMost(0f))
                            if (armed != before) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        }
                    },
                    Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        if (velocity < -flick || (armed && velocity < flick)) leave()
                        else scope.launch { x.animateTo(0f, Motion.glide()) }
                    },
                )
                // The same for someone who can't see the card move.
                .semantics(mergeDescendants = true) { customActions = listOf(CustomAccessibilityAction("Dismiss") { leave(); true }) },
        )
    }
}

/** The name of the action, held at the side the card is leaving. */
@Composable
private fun Behind(armed: Boolean, modifier: Modifier, shown: () -> Float) {
    val at by animateFloatAsState(if (armed) 1f else 0f, Motion.glide())
    Row(
        modifier.clip(CardShape).drawBehind { drawRect(lerp(Palette.navBar, Palette.swipe, at)) }.padding(horizontal = 20.dp)
            .graphicsLayer { alpha = shown() },
        Arrangement.spacedBy(8.dp, Alignment.End),
        Alignment.CenterVertically,
    ) {
        val color = lerp(Palette.muted, Palette.text, at)
        Label("Dismiss", 14.sp, weight = FontWeight.Medium, color = color, maxLines = 1)
        Icon(Icons.close, 20.dp, color, Modifier.graphicsLayer { scaleX = 1f + 0.2f * at; scaleY = 1f + 0.2f * at })
    }
}
