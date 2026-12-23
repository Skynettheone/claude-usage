package io.github.skynettheone.gauge.ui.about

import androidx.compose.runtime.Composable
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.theme.Icons

private val TOPICS = listOf(
    "Reading the numbers" to listOf(
        "5h, 7d and Fable" to "Claude's three limits: a 5-hour window, a 7-day window, and a 7-day window for Fable only. Each shows when it resets.",
        "The colours" to "Green is under 70% used, amber is 70 to 89%, and red is 90% or more.",
        "The white mark on a bar" to "Where you would be if you used the limit evenly all week. Past it, you are ahead of pace.",
    ),
    "When something looks wrong" to listOf(
        "The numbers are old" to "The laptop sends them every 10 minutes while it is on. On the laptop, this shows the last push and any error:\n`usage-widget status`",
        "It stops updating in the background" to "Open Settings and allow Refresh phone. Some phones stop apps to save battery.",
        "An account is missing" to "Accounts come from cswap. A new one appears within 10 minutes. This sends them now:\n`usage-widget push`",
        "Login expired" to "Sign in to that account again on the laptop, with its email:\n`cswap login <email>`",
        "The key was refused" to "The key was replaced on the laptop. Run this, then choose Pair again in Settings:\n`usage-widget pair`",
        "The icon doesn't match my theme" to "Icon packs made in Theme Park only cover the apps you had then. Apply your pack again to add this one.",
    ),
    "Updating" to listOf(
        "A new version of the app" to "Open About this app and tap Update. When the download is done, open it and choose Update. You stay paired. On Samsung phones, turn Auto Blocker off while you install.",
        "The laptop and your Worker" to "What's new says when they need updating too. The set-up guide has the commands.",
    ),
    "Staying safe" to listOf(
        "I lost my phone" to "In the Worker's folder on the laptop, run this and then the command it prints. The old phone works until you run both:\n`usage-widget pair --rotate`",
    ),
)

/** Answers for when a number or a screen isn't clear, without leaving the app. */
@Composable
fun HelpScreen(open: (String) -> Unit) = Page("Help") {
    TOPICS.forEach { (section, topics) ->
        SectionTitle(section)
        Group { topics.forEach { (title, text) -> ListRow(title) { Detail(text) } } }
    }
    SectionTitle("More")
    Group {
        LinkRow("Set-up guide", Icons.laptop, "The laptop helper and your Worker") { open(Links.GUIDE) }
        LinkRow("Ask on GitHub", Icons.warning, "Search known problems or report a new one") { open(Links.ISSUES) }
    }
}
