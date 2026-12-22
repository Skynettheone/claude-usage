package dev.owner.claudeusage.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.owner.claudeusage.ui.theme.Motion
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

/** Follows a finger sideways and leaves to either side when it is pushed or flicked far enough, then calls [onGone]. */
@Composable
fun Modifier.swipeAway(onGone: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val gone by rememberUpdatedState(onGone)
    val x = remember { Animatable(0f) }
    var wide by remember { mutableIntStateOf(1) }
    val flick = with(LocalDensity.current) { 600.dp.toPx() }
    fun leave(side: Float) = scope.launch {
        x.animateTo(side * wide * 1.2f, tween(220, easing = LinearOutSlowInEasing))
        gone()
    }
    return onSizeChanged { wide = it.width.coerceAtLeast(1) }
        .graphicsLayer {
            translationX = x.value
            alpha = 1f - 0.7f * (abs(x.value) / wide).coerceAtMost(1f)
        }
        .draggable(
            rememberDraggableState { scope.launch { x.snapTo(x.value + it) } },
            Orientation.Horizontal,
            onDragStopped = { velocity ->
                val flicked = abs(velocity) > flick
                val sameWay = velocity.sign == x.value.sign
                if (if (flicked) sameWay else abs(x.value) > wide * 0.35f) leave(x.value.sign)
                else scope.launch { x.animateTo(0f, Motion.glide()) }
            },
        )
        // The same for someone who can't see the card move.
        .semantics(mergeDescendants = true) {
            customActions = listOf(CustomAccessibilityAction("Remove") { leave(1f); true })
        }
}
