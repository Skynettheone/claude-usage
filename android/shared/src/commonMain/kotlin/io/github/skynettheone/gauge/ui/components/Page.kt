package io.github.skynettheone.gauge.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.skynettheone.gauge.ui.theme.Heading
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.PageEdge
import io.github.skynettheone.gauge.ui.theme.Palette

/**
 * The layout of every screen after setup: a large title with [below] under it and [action] level with the middle of
 * both, then cards, with room for the bar.
 */
@Composable
fun Page(
    title: String,
    action: @Composable () -> Unit = {},
    below: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    Modifier.fillMaxSize().background(Palette.background)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        .verticalScroll(rememberScrollState())
        // Inside the scroll, so content runs on behind the phone's gesture bar instead of being cut above it.
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
        .padding(start = PageEdge, end = PageEdge, bottom = 120.dp),
) {
    Spacer(Modifier.height(36.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Heading(title)
            below()
        }
        action()
    }
    content()
}

private const val DRAG = 0.5f

/** Pulling the page down far enough and letting go refreshes it. */
@Composable
fun PullToRefresh(onRefresh: () -> Unit, content: @Composable () -> Unit) {
    val trigger = with(LocalDensity.current) { 64.dp.toPx() }
    val refresh by rememberUpdatedState(onRefresh)
    var pulled by remember { mutableFloatStateOf(0f) }
    val connection = remember(trigger) {
        object : NestedScrollConnection {
            private fun pull(y: Float) = Offset(0f, y).also { pulled = (pulled + y * DRAG).coerceIn(0f, trigger * 1.5f) }

            override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                if (pulled > 0 && available.y < 0) pull(available.y) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                if (source == NestedScrollSource.UserInput && available.y > 0) pull(available.y) else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled <= 0) return Velocity.Zero
                if (pulled >= trigger) refresh()
                animate(pulled, 0f) { value, _ -> pulled = value }
                return available
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Palette.background).nestedScroll(connection)) {
        Box(
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 20.dp).graphicsLayer {
                alpha = (pulled / trigger).coerceIn(0f, 1f)
                rotationZ = 270f * pulled / trigger
            },
        ) { Icon(Icons.refresh, 20.dp, Palette.muted) }
        Box(Modifier.graphicsLayer { translationY = pulled }) { content() }
    }
}
