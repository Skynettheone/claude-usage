package dev.owner.claudeusage.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.domain.level
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Motion
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.theme.rememberFill
import dev.owner.claudeusage.ui.theme.textStyle
import kotlin.math.roundToInt

// A card holds one thing or one list. Nothing inside a card is boxed again: spacing, weight and colour do that work.

val CardShape = RoundedCornerShape(16.dp)

/** The one container the app uses: a slightly lighter surface with a hairline edge. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    fill: Color = Palette.card,
    edge: Color = Palette.border,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier.fillMaxWidth().clip(CardShape).background(fill).border(1.dp, edge, CardShape)
        .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
        .padding(padding),
    content = content,
)

/** A card of [ListRow]s. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier, padding = PaddingValues(vertical = 6.dp), content = content)

/** The quiet name above a card. */
@Composable
fun SectionTitle(text: String, trailing: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 10.dp),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    Label(text, 14.sp, Modifier.semantics { heading() }, FontWeight.Medium, Palette.muted)
    trailing()
}

/** One line of a card: a small mark, a title over a quiet [detail], and an optional [trailing] state. */
@Composable
fun ListRow(
    title: String,
    mark: (@Composable () -> Unit)? = null,
    titleColor: Color = Palette.text,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    detail: (@Composable () -> Unit)? = null,
) = Row(
    modifier.fillMaxWidth()
        .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
        .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically,
) {
    if (mark != null) Box(Modifier.width(20.dp), Alignment.Center) { mark() }
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Label(title, 15.sp, weight = FontWeight.Medium, color = titleColor, maxLines = 2)
        detail?.invoke()
    }
    trailing?.invoke()
}

/** A row's quiet second line. */
@Composable
fun Detail(text: String, color: Color = Palette.muted, maxLines: Int = Int.MAX_VALUE) =
    Label(text, 13.sp, color = color, lineHeight = 1.45.em, maxLines = maxLines)

/** What a row is set to, with a chevron when tapping it opens something. */
@Composable
fun Value(text: String, color: Color = Palette.muted, chevron: Boolean = false) =
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (text.isNotEmpty()) Label(text, 14.sp, color = color, maxLines = 1)
        // The drawn part of the chevron, not its box, ends on the text edge.
        if (chevron) Icon(Icons.chevronRight, 16.dp, Palette.faint, Modifier.offset(x = 5.dp))
    }

/** A row that turns something on or off. The whole row is the target. */
@Composable
fun SwitchRow(title: String, detail: String, icon: ImageVector, on: Boolean, onChange: (Boolean) -> Unit) = ListRow(
    title,
    { Icon(icon, 20.dp, Palette.muted) },
    modifier = Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange),
    trailing = { Switch(on) },
) { Detail(detail) }

@Composable
private fun Switch(on: Boolean) {
    val at by animateFloatAsState(if (on) 1f else 0f, Motion.glide())
    Canvas(Modifier.size(42.dp, 26.dp)) {
        drawRoundRect(lerp(Palette.raised, Palette.text, at), cornerRadius = CornerRadius(size.height / 2))
        val end = size.height / 2
        drawCircle(lerp(Palette.muted, Palette.background, at), 10.dp.toPx(), Offset(end + at * (size.width - 2 * end), end))
    }
}

/** Something the reader should know, with what to do about it. The whole card is the target, and [onSwipe] lets it be swiped away. */
@Composable
fun Notice(
    icon: ImageVector,
    tint: Color,
    title: String,
    text: String,
    action: String? = null,
    onClick: (() -> Unit)? = null,
    onSwipe: (() -> Unit)? = null,
) = Card(if (onSwipe == null) Modifier else Modifier.swipeAway(onSwipe), onClick = onClick) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, 20.dp, tint)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Label(title, 15.sp, weight = FontWeight.Medium, lineHeight = 1.35.em)
            Detail(text)
            if (action != null) {
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
                    Label(action, 14.sp, weight = FontWeight.Medium)
                    Icon(Icons.chevronRight, 16.dp, Palette.muted)
                }
            }
        }
    }
}

/** How much of an account is used, drawn as a small filling circle. An empty grey one means it isn't known. */
@Composable
fun UsageMark(pct: Double?, old: Boolean = false) {
    val color = if (pct == null || old) Palette.faint else Palette.bar(level(pct))
    val text = pct?.let { "${it.roundToInt()}% used" } ?: "usage not known"
    val fill by rememberFill(pct ?: 0.0)
    Canvas(Modifier.size(16.dp).semantics { contentDescription = text }) {
        val line = 1.75.dp.toPx()
        drawCircle(color, (size.minDimension - line) / 2, style = Stroke(line))
        val inset = 3.5.dp.toPx()
        val sweep = 360f * (fill / 100).coerceIn(0f, 1f)
        drawArc(color, -90f, sweep, true, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset))
    }
}

/** How full a limit is. [pace] draws the white mark where an even pace would be. */
@Composable
fun UsageBar(pct: Double, modifier: Modifier = Modifier, pace: Double? = null, old: Boolean = false) {
    val fill by rememberFill(pct)
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val thick = 5.dp.toPx()
        val top = (size.height - thick) / 2
        val round = CornerRadius(thick / 2)
        drawRoundRect(Palette.raised, Offset(0f, top), Size(size.width, thick), round)
        // Never narrower than it is tall, so 1% still shows as a dot.
        val filled = if (pct <= 0) 0f else (size.width * (fill / 100).coerceAtMost(1f)).coerceAtLeast(thick)
        drawRoundRect(if (old) Palette.faint else Palette.bar(level(pct)), Offset(0f, top), Size(filled, thick), round)
        if (pace != null) {
            val wide = 2.dp.toPx()
            val x = (size.width * (pace / 100).coerceIn(0.0, 1.0).toFloat() - wide / 2).coerceIn(0f, size.width - wide)
            drawRoundRect(Palette.text, Offset(x, 0f), Size(wide, size.height), CornerRadius(wide / 2))
        }
    }
}

/** A width that grows with the phone's font size, for columns of numbers. */
@Composable
fun TextUnit.wide(): Dp = with(LocalDensity.current) { this@wide.toDp() }

/** A command to type on the laptop. In the app's own font: phones with a custom font replace the monospace one with it. */
@Composable
fun Command(text: String, size: TextUnit = 13.sp, color: Color = Palette.text) =
    BasicText(text, style = textStyle(size, FontWeight.Medium, color, letterSpacing = 0.sp))

/** A bare icon with a full-size touch area. [name] is read aloud. */
@Composable
fun IconButton(
    icon: ImageVector,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconModifier: Modifier = Modifier,
) {
    val color by animateColorAsState(if (enabled) Palette.text else Palette.muted)
    Box(
        modifier.size(48.dp).clip(CircleShape)
            .clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = name },
        Alignment.Center,
    ) { Icon(icon, 20.dp, color, iconModifier) }
}

/** Every button is a pill of the same height, so only the fill tells them apart. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, icon: ImageVector? = null, enabled: Boolean = true) =
    Pill(
        text, onClick,
        animateColorAsState(if (enabled) Palette.background else Palette.muted).value,
        animateColorAsState(if (enabled) Palette.text else Palette.raised).value,
        icon, enabled,
    )

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, color: Color = Palette.text) =
    Pill(text, onClick, color, Palette.card, edge = Palette.border)

@Composable
private fun Pill(
    text: String,
    onClick: () -> Unit,
    color: Color,
    fill: Color,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    edge: Color = fill,
) = Row(
    // Grows with the text when the phone's font size is large.
    Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape).background(fill).border(1.dp, edge, CircleShape)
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
