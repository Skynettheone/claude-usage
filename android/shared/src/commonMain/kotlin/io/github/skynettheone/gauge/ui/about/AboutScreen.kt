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
import io.github.skynettheone.gauge.data.UpdateState
import io.github.skynettheone.gauge.domain.formatAge
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.components.SwitchRow
import io.github.skynettheone.gauge.ui.components.Value
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Palette
import kotlin.time.Clock
import kotlin.time.Instant

/** What the app is, which version this is, and who else's work is in it. */
@Composable
fun AboutScreen(
    version: String,
    onLicences: () -> Unit,
    open: (String) -> Unit,
    updates: UpdateState = UpdateState(),
    daily: Boolean = true,
    onCheck: () -> Unit = {},
    onDaily: (Boolean) -> Unit = {},
    now: Instant = Clock.System.now(),
) = Page(
    "About",
    below = { Intro("Claude usage limits on your home screen, for every account you keep in cswap.") },
) {
    SectionTitle("App")
    Group {
        ListRow("Version", { Mark(Icons.info) }, trailing = { Value(version) })
        ListRow("Developer", { Mark(Icons.person) }, onClick = { open(Links.DEVELOPER) }, trailing = { Value("Skynettheone", chevron = true) })
        LinkRow("Source code", Icons.terminal, "Free and open source, MIT licence") { open(Links.SOURCE) }
        LinkRow("Report a problem", Icons.warning, "Or suggest something, on GitHub") { open(Links.ISSUES) }
    }

    SectionTitle("Updates")
    Group {
        val newer = updates.available
        if (newer != null) {
            ListRow(
                "Update to $newer", { Icon(Icons.download, 20.dp, Palette.greenText) }, Palette.greenText,
                onClick = { open(Links.apk(newer)) }, trailing = { Value("", chevron = true) },
            ) { Detail("Downloads from GitHub. Open the file to install it") }
        }
        ListRow("Check for updates", { Mark(Icons.refresh) }, onClick = onCheck) { Detail(updates.words(now)) }
        LinkRow("What's new", Icons.fresh, "The changes in each version") { open(Links.RELEASES) }
        SwitchRow("Check every day", "Asks GitHub, and tells you once", Icons.bell, daily, onDaily)
    }

    SectionTitle("Credits")
    Group {
        LinkRow("cswap", Icons.people, "By Onur Cetinkol. The source of the numbers") { open(Links.CSWAP) }
        LinkRow("Open-source licences", Icons.log, "The libraries and fonts inside this app", onLicences)
    }
    Footnote("An independent project, not made or endorsed by Anthropic. Claude is a trademark of Anthropic.")
}

private fun UpdateState.words(now: Instant): String {
    val age = checkedAt?.let { "Checked ${formatAge(it, now).replace("now", "just now")}" }
    return when {
        checking -> "Asking GitHub"
        failed -> "Couldn't get an answer from GitHub. Try again later"
        age == null -> "Not checked yet"
        available != null -> age
        else -> "This is the newest version. $age"
    }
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
