package dev.owner.claudeusage.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.domain.Level
import dev.owner.claudeusage.res.Res
import dev.owner.claudeusage.res.inter
import org.jetbrains.compose.resources.Font

/** The boards' soft-dark colours (design §8). */
object Palette {
    val background = Color(0xFF0B0B0C)
    val card = Color(0xFF18181A)
    val border = Color(0xFF2A2A2D)
    val divider = Color(0xFF242428)
    val text = Color(0xFFEDEDED)
    val muted = Color(0xFF8E8E93)
    val soft = Color(0xFFB0B0B5)

    /** Hints in empty fields, and marks with nothing to show. */
    val faint = Color(0xFF77777D)
    val iconTile = Color(0xFF232327)
    val spark = Color(0xFFD97757)
    val greenText = Color(0xFF6FD08C)
    val greenNote = Color(0xFF8FD9A6)
    val greenTile = Color(0xFF12261A)
    val amberText = Color(0xFFF5B73B)
    val amberTile = Color(0xFF3A2C10)
    val redText = Color(0xFFF47A7D)

    fun bar(level: Level) = when (level) {
        Level.Green -> Color(0xFF2FB457)
        Level.Amber -> Color(0xFFF2B01E)
        Level.Red -> Color(0xFFE5484D)
    }
}

private val LocalFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

@Composable
fun GaugeTheme(content: @Composable () -> Unit) {
    val inter = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
            Font(Res.font.inter, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
        },
    )
    CompositionLocalProvider(LocalFont provides inter, content = content)
}

/**
 * Inter. [tabular] makes digits equally wide for numbers in columns; leave it off for words, because it also
 * stretches hyphens ("usage - widget"). The boards also ask for cv11, but the web font they load ignores it.
 */
@Composable
fun textStyle(
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Palette.text,
    lineHeight: TextUnit = TextUnit.Unspecified,
    letterSpacing: TextUnit = (-0.011).em,
    align: TextAlign = TextAlign.Unspecified,
    tabular: Boolean = false,
) = TextStyle(
    color = color,
    fontSize = size,
    fontWeight = weight,
    fontFamily = LocalFont.current,
    fontFeatureSettings = if (tabular) "tnum" else null,
    lineHeight = lineHeight,
    letterSpacing = letterSpacing,
    textAlign = align,
)

@Composable
fun Label(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Palette.text,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Unspecified,
) = BasicText(
    text,
    modifier,
    textStyle(size, weight, color, lineHeight, align = align),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** The heading of the pairing screens. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    BasicText(text, modifier, textStyle(28.sp, FontWeight.SemiBold, lineHeight = 1.18.em, letterSpacing = (-0.022).em))
