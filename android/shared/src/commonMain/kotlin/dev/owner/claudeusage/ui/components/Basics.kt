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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette

/** A rounded card of [ListRow]s (`.gp`). */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(Palette.card).border(1.dp, Palette.border, shape)
            .padding(horizontal = 17.dp, vertical = 1.dp),
        content = content,
    )
}

/** One row of a [Group] (`.li`), with a hairline above every row but the first. */
@Composable
fun ListRow(first: Boolean, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).drawBehind {
        if (!first) drawLine(Palette.divider, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
    },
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

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, icon: ImageVector? = null, enabled: Boolean = true) =
    ButtonRow(text, onClick, 54.dp, 18.dp, Palette.background, FontWeight.SemiBold, 16, icon, enabled, fill = Palette.text)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit) =
    ButtonRow(text, onClick, 48.dp, 16.dp, Palette.text, FontWeight.Medium, 15, border = Palette.border)

@Composable
fun TextButton(text: String, onClick: () -> Unit) =
    ButtonRow(text, onClick, 44.dp, 16.dp, Palette.soft, FontWeight.Medium, 15)

@Composable
private fun ButtonRow(
    text: String,
    onClick: () -> Unit,
    height: Dp,
    radius: Dp,
    color: Color,
    weight: FontWeight,
    size: Int,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    fill: Color = Color.Transparent,
    border: Color = Color.Transparent,
) {
    val shape = RoundedCornerShape(radius)
    Row(
        // Grows with the text when the phone's font size is large.
        Modifier.fillMaxWidth().heightIn(min = height).clip(shape)
            .background(if (enabled) fill else fill.copy(alpha = fill.alpha * .5f)).border(1.dp, border, shape)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, 20.dp, color)
        Label(text, size.sp, weight = weight, color = color)
    }
}
