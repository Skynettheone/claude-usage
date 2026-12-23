package io.github.skynettheone.gauge.ui.about

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.components.Value
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Palette

/** What the app is, which version this is, and who else's work is in it. */
@Composable
fun AboutScreen(version: String, onLicences: () -> Unit, open: (String) -> Unit) = Page(
    "About",
    below = { Intro("Claude usage limits on your home screen, for every account you keep in cswap.") },
) {
    SectionTitle("App")
    Group {
        ListRow("Version", { Mark(Icons.info) }, trailing = { Value(version) })
        ListRow("Developer", { Mark(Icons.person) }, onClick = { open(Links.DEVELOPER) }, trailing = { Value("Skynettheone", chevron = true) })
        LinkRow("What's new", Icons.fresh, "Release notes and newer versions") { open(Links.RELEASES) }
        LinkRow("Source code", Icons.terminal, "Free and open source, MIT licence") { open(Links.SOURCE) }
        LinkRow("Report a problem", Icons.warning, "Or suggest something, on GitHub") { open(Links.ISSUES) }
    }

    SectionTitle("Credits")
    Group {
        LinkRow("cswap", Icons.people, "By Onur Cetinkol. The source of the numbers") { open(Links.CSWAP) }
        LinkRow("Open-source licences", Icons.log, "The libraries and fonts inside this app", onLicences)
    }
    Footnote("An independent project, not made or endorsed by Anthropic. Claude is a trademark of Anthropic.")
}

/** A page's opening words, under its title. */
@Composable
internal fun Intro(text: String) = Label(text, 15.sp, Modifier.padding(top = 4.dp), color = Palette.muted, lineHeight = 1.5.em)

@Composable
private fun Footnote(text: String) =
    // Narrower than the cards, so its sentences run on instead of each filling a line.
    Label(text, 13.sp, Modifier.fillMaxWidth().padding(start = 24.dp, top = 24.dp, end = 24.dp), color = Palette.muted, lineHeight = 1.5.em, align = TextAlign.Center)

@Composable
private fun Mark(icon: ImageVector) = Icon(icon, 20.dp, Palette.muted)

@Composable
internal fun LinkRow(title: String, icon: ImageVector, detail: String, onClick: () -> Unit) =
    ListRow(title, { Mark(icon) }, onClick = onClick, trailing = { Value("", chevron = true) }) { Detail(detail) }
