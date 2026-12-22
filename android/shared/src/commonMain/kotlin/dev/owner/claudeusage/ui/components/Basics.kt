package dev.owner.claudeusage.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.domain.level
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.theme.textStyle
import kotlin.math.roundToInt

// Content sits straight on the page and spacing groups it. A container is for something you tap, type in or aim,
// or for the one thing a screen lifts out, and never goes inside another container.

/** One line of a list: a small mark, a title over a quiet [detail], and an optional [trailing] state. */
@Composable
fun ListRow(
    mark: @Composable () -> Unit,
    title: String,
    trailing: @Composable () -> Unit = {},
    detail: @Composable () -> Unit,
) = Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Box(Modifier.width(20.dp)) { mark() }
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Label(title, 15.sp, weight = FontWeight.Medium, maxLines = 1)
        detail()
    }
    trailing()
}

/** How much of an account is used, drawn as a small filling circle. An empty grey one means it isn't known. */
@Composable
fun UsageMark(pct: Double?) {
    val color = pct?.let { Palette.bar(level(it)) } ?: Palette.faint
    val text = pct?.let { "${it.roundToInt()}% used" } ?: "usage not known"
    Canvas(Modifier.size(16.dp).semantics { contentDescription = text }) {
        val line = 1.75.dp.toPx()
        drawCircle(color, (size.minDimension - line) / 2, style = Stroke(line))
        val inset = 3.5.dp.toPx()
        val sweep = 360f * ((pct ?: 0.0) / 100).coerceIn(0.0, 1.0).toFloat()
        drawArc(color, -90f, sweep, true, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset))
    }
}

/** A command to type on the laptop. */
@Composable
fun Command(text: String, size: TextUnit = 13.sp, color: Color = Palette.text) =
    BasicText(text, style = textStyle(size, color = color, letterSpacing = 0.sp).copy(fontFamily = FontFamily.Monospace))

/** Every button is a pill of the same height, so only the fill tells them apart. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, icon: ImageVector? = null, enabled: Boolean = true) =
    if (enabled) Pill(text, onClick, Palette.background, Palette.text, icon)
    else Pill(text, onClick, Palette.muted, Palette.iconTile, icon, enabled = false)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit) = Pill(text, onClick, Palette.text, Palette.card)

@Composable
private fun Pill(
    text: String,
    onClick: () -> Unit,
    color: Color,
    fill: Color,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) = Row(
    // Grows with the text when the phone's font size is large.
    Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape).background(fill)
        .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, 18.dp, color)
    Label(text, 15.sp, Modifier.weight(1f, fill = false), FontWeight.Medium, color, align = TextAlign.Center)
}

/** A short line centred above a button: a promise, or what went wrong. The icon stays beside the first word when it wraps. */
@Composable
fun StatusLine(text: String, color: Color, icon: ImageVector? = null, iconTint: Color = color) =
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Alignment.Center) {
        BasicText(
            buildAnnotatedString {
                if (icon != null) appendInlineContent("icon", " ")
                append(text)
            },
            style = textStyle(13.sp, color = color, lineHeight = 1.4.em, align = TextAlign.Center),
            inlineContent = if (icon == null) emptyMap() else mapOf(
                "icon" to InlineTextContent(Placeholder(1.75.em, 1.4.em, PlaceholderVerticalAlign.TextCenter)) {
                    Box(Modifier.fillMaxHeight(), Alignment.CenterStart) { Icon(icon, 16.dp, iconTint) }
                },
            ),
        )
    }
