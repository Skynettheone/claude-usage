package io.github.skynettheone.gauge.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.res.Res
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.components.Value
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Palette

/** Something in the app that others wrote. [file] is its licence, in composeResources/files/licences. */
enum class Licence(val title: String, val terms: String, val file: String) {
    App("Claude Usage", "MIT", "claude-usage"),
    Cswap("cswap (claude-swap)", "MIT", "cswap"),
    Kotlin("Kotlin and kotlinx", "Apache 2.0", "apache-2.0"),
    Compose("Compose Multiplatform", "Apache 2.0", "apache-2.0"),
    AndroidX("AndroidX and Guava", "Apache 2.0", "apache-2.0"),
    Ktor("Ktor", "Apache 2.0", "apache-2.0"),
    OkHttp("OkHttp and Okio", "Apache 2.0", "apache-2.0"),
    ZXing("ZXing", "Apache 2.0", "apache-2.0"),
    Protobuf("Protocol Buffers", "BSD 3-Clause", "protobuf"),
    Slf4j("SLF4J", "MIT", "slf4j"),
    Lucide("Lucide icons", "ISC and MIT", "lucide"),
    Inter("Inter", "SIL Open Font License 1.1", "inter"),
    Mono("JetBrains Mono", "SIL Open Font License 1.1", "jetbrains-mono"),
}

@Composable
fun LicencesScreen(onOpen: (Licence) -> Unit) = Page(
    "Licences",
    below = { Intro("The work of others that this app is built with. Tap one to read its licence.") },
) {
    SectionTitle("In this app")
    Group {
        Licence.entries.forEach {
            ListRow(it.title, onClick = { onOpen(it) }, trailing = { Value("", chevron = true) }) { Detail(it.terms) }
        }
    }
}

@Composable
fun LicenceScreen(licence: Licence) = Page(licence.title, below = { Intro(licence.terms) }) {
    val text by produceState("", licence) { value = Res.readBytes("files/licences/${licence.file}.txt").decodeToString() }
    Column(Modifier.padding(top = 24.dp), Arrangement.spacedBy(12.dp)) {
        paragraphs(text).forEach { Label(it, 13.sp, color = Palette.muted, lineHeight = 1.5.em) }
    }
}

/** Licence files break their lines for a wide page, so each paragraph is joined to wrap to the phone's width instead. */
internal fun paragraphs(text: String): List<String> = text
    // Drawn lines, and headings such as PREAMBLE, stand on their own.
    .replace(Regex("""(?m)^-{5,}\s*$"""), "\n")
    .replace(Regex("""(?m)^([A-Z][A-Z &]{4,})$"""), "$1\n")
    .split(Regex("""\n\s*\n"""))
    .map { it.trim().replace(Regex("""\s+"""), " ") }
    .filter { part -> part.any(Char::isLetterOrDigit) }
