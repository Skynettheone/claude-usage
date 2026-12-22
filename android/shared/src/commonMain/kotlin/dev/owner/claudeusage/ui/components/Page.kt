package dev.owner.claudeusage.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.ui.theme.Heading
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette

/** The three tabs of the navigation bar. */
enum class Tab(val label: String) { Usage("Usage"), Alerts("Alerts"), Settings("Settings") }

/** The layout of every screen after setup: a large title, then cards. Without [onBack] it leaves room for the bar. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    below: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    Modifier.fillMaxSize().background(Palette.background)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        .verticalScroll(rememberScrollState())
        // Inside the scroll, so content runs on behind the phone's gesture bar instead of being cut above it.
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
        .padding(start = 20.dp, end = 20.dp, bottom = if (onBack == null) 120.dp else 32.dp),
) {
    if (onBack == null) {
        Spacer(Modifier.height(36.dp))
    } else {
        // The chevron itself sits on the page edge; its touch area reaches past it.
        IconButton(Icons.chevronLeft, "Back", onBack, Modifier.padding(vertical = 6.dp).offset(x = (-21).dp))
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Heading(title, Modifier.weight(1f))
        action()
    }
    below()
    content()
}

/** The floating bar. The tab you are on is lit; [alert] puts a dot on Alerts. */
@Composable
fun NavBar(current: Tab, alert: Boolean, onTab: (Tab) -> Unit, modifier: Modifier = Modifier) = Box(
    // Content fades out under the bar instead of being cut by it.
    modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Palette.background.copy(alpha = 0f), Palette.background)))
        .windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 28.dp, bottom = 16.dp),
    Alignment.Center,
) {
    Row(
        Modifier.shadow(24.dp, CircleShape).clip(CircleShape).background(Palette.navBar).border(1.dp, Palette.navEdge, CircleShape)
            .padding(5.dp).selectableGroup(),
        Arrangement.spacedBy(2.dp),
    ) {
        for (tab in Tab.entries) {
            val on = tab == current
            val color = if (on) Palette.text else Palette.muted
            Column(
                Modifier.widthIn(min = 92.dp).heightIn(min = 52.dp).clip(CircleShape)
                    .then(if (on) Modifier.background(Palette.lit) else Modifier)
                    .selectable(on, role = Role.Tab, onClick = { onTab(tab) })
                    .then(if (tab == Tab.Alerts && alert) Modifier.semantics { contentDescription = "Something needs attention" } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Box {
                    Icon(tab.icon, 20.dp, color)
                    if (tab == Tab.Alerts && alert) {
                        Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-1).dp).size(7.dp).background(Palette.amberText, CircleShape))
                    }
                }
                Label(tab.label, 11.sp, weight = FontWeight.Medium, color = color, maxLines = 1)
            }
        }
    }
}

private val Tab.icon: ImageVector
    get() = when (this) {
        Tab.Usage -> Icons.gauge
        Tab.Alerts -> Icons.bell
        Tab.Settings -> Icons.settings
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
