package io.github.skynettheone.gauge.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How things move: quick to start, soft to stop, and never bouncing. Android's "remove animations" setting turns all of it off. */
object Motion {
    val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** For parts that follow a tap. A spring carries on from where it is when it's tapped again halfway. */
    fun <T> glide(): SpringSpec<T> = spring(stiffness = 650f)

    /**
     * One page making way for another. [direction] is 1 when going deeper or to a tab on the right, -1 when coming
     * back, and 0 to only fade. Tabs are neighbours, so they move less than a page that [opens] on top.
     */
    fun page(direction: Int, opens: Boolean): ContentTransform {
        val part = if (opens) 5 else 12
        return (fadeIn(tween(200, 50, ease)) + slideInHorizontally(tween(320, 0, ease)) { direction * it / part }) togetherWith
            (fadeOut(tween(100)) + slideOutHorizontally(tween(320, 0, ease)) { -direction * it / (part * 2) })
    }
}

/** A gauge's fill in percent: from empty the first time it is seen, then from the old value to the new one. */
@Composable
fun rememberFill(pct: Double): State<Float> {
    var seen by rememberSaveable { mutableStateOf(false) }
    val fill = remember { Animatable(if (seen) pct.toFloat() else 0f) }
    LaunchedEffect(pct) {
        seen = true
        fill.animateTo(pct.toFloat(), tween(700, 0, Motion.ease))
    }
    return fill.asState()
}

private class Held<T>(var value: T?) {
    var open = false
    var turn = 0
}

/** As wide as the screen, so a card inside can leave past its side instead of being cut at the page's edge. */
private fun Modifier.toScreenEdges() = layout { measurable, constraints ->
    val edge = PageEdge.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * edge))
    layout((placeable.width - 2 * edge).coerceAtLeast(0), placeable.height) { placeable.place(-edge, 0) }
}

/** Opens to make room for [item] and closes when it goes, so what is below glides instead of jumping. */
@Composable
fun <T : Any> Reveal(item: T?, content: @Composable (T) -> Unit) {
    // Still drawn while it closes.
    val last = remember { Held(item) }
    if (item != null) {
        last.value = item
        if (!last.open) last.turn++
    }
    last.open = item != null
    AnimatedVisibility(
        item != null,
        Modifier.toScreenEdges(),
        enter = expandVertically(Motion.glide()) + fadeIn(tween(220, 60)),
        exit = shrinkVertically(Motion.glide()) + fadeOut(tween(120)),
    ) {
        // What was swiped away starts in its place again if it comes back while the space still closes.
        Box(Modifier.padding(horizontal = PageEdge)) { key(last.turn) { last.value?.let { content(it) } } }
    }
}

/** What a tap looks like: the surface lights up under the finger and fades after it. */
internal object PressLight : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 1
}

private class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private val light = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            var rise: Job? = null
            source.interactions.collect {
                when (it) {
                    is PressInteraction.Press -> rise = launch { light.animateTo(1f, tween(70)) }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        val started = rise
                        // Even the quickest tap lights up fully before it fades.
                        launch { started?.join(); light.animateTo(0f, tween(260)) }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (light.value > 0f) drawRect(Palette.muted, alpha = 0.14f * light.value)
    }
}
