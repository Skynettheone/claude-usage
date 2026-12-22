package dev.owner.claudeusage.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.theme.textStyle

/** How far a card's content sits from its edge. Text outside a card lines up with it. */
val CardInset = 17.dp

/** A rounded card of [ListRow]s (`.gp`). */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(Palette.card).border(1.dp, Palette.border, shape)
            .padding(horizontal = CardInset, vertical = 1.dp),
        content = content,
    )
}

/** One row of a [Group] (`.li`), with a hairline above every row but the first. Every row gets the same padding. */
@Composable
fun ListRow(first: Boolean, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).drawBehind {
        if (!first) drawLine(Palette.divider, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
    }.padding(vertical = 14.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically,
    content,
)

/** A tinted square behind an icon (`.ic`). */
@Composable
fun IconTile(icon: ImageVector, tint: Color = Palette.text, tile: Color = Palette.iconTile) =
    Box(Modifier.size(36.dp).background(tile, RoundedCornerShape(12.dp)), Alignment.Center) { Icon(icon, 18.dp, tint) }

@Composable
fun Dot(color: Color, modifier: Modifier = Modifier) = Box(modifier.size(8.dp).background(color, CircleShape))

@Composable
fun Chip(text: String, color: Color, background: Color) = Label(
    text, 11.sp,
    Modifier.background(background, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
    FontWeight.Medium, color, maxLines = 1,
)

/** Every button is a full pill of the same height, so only the fill tells them apart. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, icon: ImageVector? = null, enabled: Boolean = true) =
    Pill(text, onClick, Palette.background, FontWeight.SemiBold, icon, enabled, fill = Palette.text)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit) =
    Pill(text, onClick, Palette.text, FontWeight.Medium, border = Palette.border)

@Composable
private fun Pill(
    text: String,
    onClick: () -> Unit,
    color: Color,
    weight: FontWeight,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    fill: Color = Color.Transparent,
    border: Color = Color.Transparent,
) = Row(
    // Grows with the text when the phone's font size is large.
    Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(CircleShape)
        .background(if (enabled) fill else fill.copy(alpha = fill.alpha * .5f)).border(1.dp, border, CircleShape)
        .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
    Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, 20.dp, color)
    Label(text, 16.sp, Modifier.weight(1f, fill = false), weight, color, align = TextAlign.Center)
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
                "icon" to InlineTextContent(Placeholder(2.em, 1.4.em, PlaceholderVerticalAlign.TextCenter)) {
                    Box(Modifier.fillMaxHeight(), Alignment.CenterStart) { Icon(icon, 18.dp, iconTint) }
                },
            ),
        )
    }
