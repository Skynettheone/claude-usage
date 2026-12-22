package dev.owner.claudeusage.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.domain.Level
import dev.owner.claudeusage.res.Res
import dev.owner.claudeusage.res.inter
import dev.owner.claudeusage.res.mono
import org.jetbrains.compose.resources.Font

/** Linear's near-black page and quiet surfaces, with the boards' colours for how full a limit is. */
object Palette {
    val background = Color(0xFF08090A)
    val card = Color(0xFF111214)
    val border = Color(0xFF1F2124)

    /** Tracks, switches that are off, and buttons that can't be pressed. */
    val raised = Color(0xFF26282C)

    /** Bars of a chart that aren't the chosen one. */
    val chart = Color(0xFF4B4F57)

    /** The navigation bar, its edge, and the tab you are on. */
    val navBar = Color(0xFF17181B)
    val navEdge = Color(0xFF2B2D32)
    val lit = Color(0xFF2A2C31)

    /** The tag beside an account's name. */
    val chip = Color(0xFF232327)
    val chipText = Color(0xFFB0B0B5)

    /** Behind a command, like code in a README. */
    val code = Color(0xFF1E2024)

    /** Behind a card that will be dismissed when it is let go. */
    val swipe = Color(0xFF3A4A6B)

    val text = Color(0xFFF7F8F8)
    val muted = Color(0xFF8A8F98)

    /** Quiet words over the camera, where [muted] would be too dark. */
    val soft = Color(0xFFC4C7CC)

    /** Hints in empty fields, and marks with nothing to show. */
    val faint = Color(0xFF6B7079)
    val spark = Color(0xFFD97757)
    val greenText = Color(0xFF6FD08C)
    val greenNote = Color(0xFF8FD9A6)
    val greenCard = Color(0xFF0E1912)
    val greenEdge = Color(0xFF1B3324)
    val amberText = Color(0xFFF5B73B)
    val redText = Color(0xFFF47A7D)
    val blueText = Color(0xFF82B4FF)

    fun bar(level: Level) = when (level) {
        Level.Green -> Color(0xFF2FB457)
        Level.Amber -> Color(0xFFF2B01E)
        Level.Red -> Color(0xFFE5484D)
    }
}

/** The space between a page's cards and the sides of the screen. */
val PageEdge = 20.dp

private val LocalFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }
private val LocalMono = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }

@Composable
fun GaugeTheme(content: @Composable () -> Unit) {
    val inter = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
            Font(Res.font.inter, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
        },
    )
    // Bundled, because phones with a custom font replace the system's monospace one with it.
    val mono = FontFamily(Font(Res.font.mono))
    CompositionLocalProvider(LocalFont provides inter, LocalMono provides mono, LocalIndication provides PressLight, content = content)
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

/** JetBrains Mono, for commands and the log. */
@Composable
fun codeStyle(size: TextUnit, color: Color = Palette.text, lineHeight: TextUnit = TextUnit.Unspecified) =
    textStyle(size, color = color, lineHeight = lineHeight, letterSpacing = 0.sp).copy(fontFamily = LocalMono.current)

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
    tabular: Boolean = false,
) = BasicText(
    text,
    modifier,
    textStyle(size, weight, color, lineHeight, align = align, tabular = tabular),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** The large title of a screen. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    BasicText(text, modifier.semantics { heading() }, textStyle(28.sp, FontWeight.SemiBold, lineHeight = 1.18.em, letterSpacing = (-0.022).em))
