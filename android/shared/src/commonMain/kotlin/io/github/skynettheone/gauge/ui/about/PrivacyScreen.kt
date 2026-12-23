package io.github.skynettheone.gauge.ui.about

import androidx.compose.runtime.Composable
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.theme.Icons

// PRIVACY.md says the same at more length. Change both together.
private val POLICY = listOf(
    "On this phone" to listOf(
        "Your Worker's link and key" to "Encrypted with a key that never leaves this phone.",
        "Your usage" to "The latest numbers with account names, emails and plans, recent alerts and 8 days of usage history.",
        "Activity log" to "The last 300 things the app did, without your link or key.",
        "Deleting it" to "Disconnect this phone in Settings, or uninstall the app. None of it is backed up.",
    ),
    "In your Cloudflare account" to listOf(
        "What the laptop sends" to "Each account's name, email, plan, limits and login expiry. Never your Claude login or your conversations.",
        "Cloud backup tokens" to "Only if you add them. Stored encrypted, and never sent to the phone.",
    ),
    "Who the app talks to" to listOf(
        "Your Worker" to "To get your usage. Nothing about you or your accounts goes anywhere else.",
        "GitHub" to "Once a day, and when you tap Check for updates, to ask which version of this app is the newest. Like any website, it sees this phone's internet address. You can turn the daily check off in About.",
        "Anthropic" to "Never from this app. With cloud backup on, your Worker asks Anthropic for the limits of the accounts you gave it a token for.",
    ),
    "Permissions" to listOf(
        "Camera" to "Only to scan the pairing code. No picture is saved or sent.",
        "Notifications and background use" to "To tell you about your limits and new versions, and to keep the widget current.",
    ),
)

@Composable
fun PrivacyScreen(open: (String) -> Unit) = Page(
    "Privacy",
    below = { Intro("No ads, no tracking and no server of ours. Your numbers stay on your laptop, your Cloudflare account and this phone.") },
) {
    POLICY.forEach { (section, facts) ->
        SectionTitle(section)
        Group { facts.forEach { (title, text) -> ListRow(title) { Detail(text) } } }
    }
    SectionTitle("More")
    Group { LinkRow("Full privacy policy", Icons.shield, "With its date and past changes") { open(Links.PRIVACY) } }
}
