package dev.owner.claudeusage.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.data.AppSettings
import dev.owner.claudeusage.domain.Account
import dev.owner.claudeusage.domain.CloudBackup
import dev.owner.claudeusage.domain.NotifyKind
import dev.owner.claudeusage.domain.QuietHours
import dev.owner.claudeusage.domain.Source
import dev.owner.claudeusage.domain.UsageSnapshot
import dev.owner.claudeusage.domain.formatAge
import dev.owner.claudeusage.domain.formatSpan
import dev.owner.claudeusage.domain.laptopOffFor
import dev.owner.claudeusage.ui.components.Card
import dev.owner.claudeusage.ui.components.Command
import dev.owner.claudeusage.ui.components.Detail
import dev.owner.claudeusage.ui.components.Group
import dev.owner.claudeusage.ui.components.ListRow
import dev.owner.claudeusage.ui.components.Page
import dev.owner.claudeusage.ui.components.PrimaryButton
import dev.owner.claudeusage.ui.components.SecondaryButton
import dev.owner.claudeusage.ui.components.SectionTitle
import dev.owner.claudeusage.ui.components.SwitchRow
import dev.owner.claudeusage.ui.components.Value
import dev.owner.claudeusage.ui.setup.SetupPage
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Motion
import dev.owner.claudeusage.ui.theme.Palette
import kotlin.time.Instant
import kotlinx.datetime.LocalTime

val NIGHT = QuietHours(LocalTime(0, 0), LocalTime(7, 0))

/** Where a tap on the Settings screen leads. */
class SettingsActions(
    val cloud: () -> Unit = {},
    val widgets: () -> Unit = {},
    val pair: () -> Unit = {},
    val disconnect: () -> Unit = {},
)

/** Board 6. */
@Composable
fun SettingsScreen(
    snapshot: UsageSnapshot?,
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    actions: SettingsActions,
    now: Instant,
) = Page("Settings") {
    val accounts = snapshot?.accounts.orEmpty()
    SectionTitle("Data")
    Group {
        val seen = snapshot?.laptopLastSeen
        val off = snapshot?.let { laptopOffFor(it, now) }
        ListRow("Laptop", { Icon(Icons.laptop, 20.dp, Palette.muted) }, trailing = {
            when {
                seen == null -> Value("Not seen yet")
                off != null -> Value("Off for ${formatSpan(off)}", Palette.blueText)
                else -> Value("Online", Palette.greenText)
            }
        }) { Detail(if (seen == null) "Sends every 10 min" else "Sent ${formatAge(seen, now).replace("now", "just now")}, every 10 min") }
        ListRow("Cloud backup", { Icon(Icons.cloud, 20.dp, Palette.muted) }, onClick = actions.cloud, trailing = {
            Value("${accounts.count { it.cloudBackup == CloudBackup.Ready }} of ${accounts.size}", chevron = true)
        }) { Detail("Used after 25 min without the laptop") }
        ListRow("Refresh phone", { Icon(Icons.refresh, 20.dp, Palette.muted) }, trailing = { Value("Every 15 min") })
    }

    SectionTitle("Notify me when")
    Group {
        val notify = settings.notify
        for ((kind, row) in NOTIFY_ROWS) {
            val (title, detail, icon) = row
            SwitchRow(title, detail, icon, kind in notify.enabled) { on ->
                onChange { s ->
                    val enabled = s.notify.enabled
                    s.copy(notify = s.notify.copy(enabled = if (on) enabled + kind else enabled - kind))
                }
            }
        }
        SwitchRow("Quiet hours", "Silent from 00:00 to 07:00", Icons.moon, notify.quiet != null) { on ->
            onChange { it.copy(notify = it.notify.copy(quiet = if (on) NIGHT else null)) }
        }
    }

    SectionTitle("Widgets")
    Group {
        val widget = settings.widget
        ListRow("Accounts and order", { Icon(Icons.widget, 20.dp, Palette.muted) }, onClick = actions.widgets, trailing = {
            val shown = accounts.count { it.alias !in widget.hidden }
            Value(if (shown == accounts.size) "All $shown" else "$shown of ${accounts.size}", chevron = true)
        })
        ListRow(
            "Numbers show", { Icon(Icons.percent, 20.dp, Palette.muted) },
            onClick = { onChange { it.copy(widget = it.widget.copy(showUsed = !it.widget.showUsed)) } },
            trailing = { Value(if (widget.showUsed) "% used" else "% left", Palette.text) },
        ) { Detail("Tap to switch") }
    }

    SectionTitle("Connection")
    Group {
        ListRow("Pair again", { Icon(Icons.link, 20.dp, Palette.muted) }, onClick = actions.pair, trailing = { Value("", chevron = true) })
        ListRow("Disconnect this phone", { Icon(Icons.unlink, 20.dp, Palette.redText) }, Palette.redText, onClick = actions.disconnect)
    }
    Label(
        "Claude usage 1.0, runs in your own Cloudflare account", 13.sp,
        Modifier.fillMaxWidth().padding(top = 24.dp), color = Palette.muted, align = TextAlign.Center,
    )
}

private val NOTIFY_ROWS by lazy {
    listOf(
        NotifyKind.UsableAgain to Triple("Usable again", "A 5h or 7d limit resets", Icons.fresh),
        NotifyKind.Past90 to Triple("Past 90%", "Any limit, once per window", Icons.percent),
        NotifyKind.RunningOut to Triple("Running out early", "7d pace, twice a day at most", Icons.trend),
        NotifyKind.LoginExpiring to Triple("Login expiring", "3 days before", Icons.key),
    )
}

/** Board 7: which accounts the cloud can check, and how to add the rest. */
@Composable
fun CloudScreen(accounts: List<Account>, onBack: () -> Unit, now: Instant) = Page(
    "Cloud backup",
    onBack,
    below = {
        Label(
            "When the laptop has been quiet for 25 minutes, the cloud checks each account that has a token.",
            15.sp, Modifier.padding(top = 4.dp), color = Palette.muted, lineHeight = 1.5.em,
        )
    },
) {
    SectionTitle("Accounts")
    if (accounts.isEmpty()) Card { Detail("Accounts added in cswap on the laptop appear here.") }
    else Group {
        accounts.forEach { a ->
            val ready = a.cloudBackup == CloudBackup.Ready
            ListRow(a.alias, { Icon(Icons.cloud, 20.dp, if (ready) Palette.blueText else Palette.faint) }, trailing = {
                when (a.cloudBackup) {
                    CloudBackup.Ready -> Value("Ready", Palette.greenText)
                    CloudBackup.None -> Value("Missing", Palette.amberText)
                    CloudBackup.TokenInvalid -> Value("Refused", Palette.amberText)
                }
            }) {
                val at = a.fetchedAt
                Detail(
                    when {
                        a.cloudBackup == CloudBackup.None -> "Not set up"
                        a.cloudBackup == CloudBackup.TokenInvalid -> "Its token stopped working"
                        a.source == Source.Cloud && at != null -> "Checked ${formatAge(at, now).replace("now", "just now")}"
                        else -> "Waiting while the laptop is on"
                    },
                )
            }
        }
    }

    val missing = accounts.filter { it.cloudBackup != CloudBackup.Ready }
    if (missing.isNotEmpty()) {
        SectionTitle(if (missing.size == 1) "Add ${missing.single().alias}" else "Add the missing ones")
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail("On the laptop, run this and sign in to the account in the browser:")
                Command("claude setup-token")
                Detail("Copy the token it shows. Then run this and paste it:", Palette.muted)
                missing.forEach { Command("usage-widget token add ${it.alias}") }
            }
        }
    }
    Label(
        "Tokens are stored encrypted in your own Cloudflare account, never on this phone. " +
            "Removing an account in cswap deletes its token.",
        13.sp, Modifier.padding(top = 20.dp), color = Palette.muted, lineHeight = 1.5.em,
    )
}

/** Asks before forgetting the pairing. */
@Composable
fun DisconnectScreen(onDisconnect: () -> Unit, onKeep: () -> Unit) = SetupPage(
    Icons.unlink, Palette.redText,
    title = "Disconnect\nthis phone?",
    text = "The app stops getting new numbers. You can pair again at any time.",
    buttons = {
        PrimaryButton("Keep it connected", onKeep)
        SecondaryButton("Disconnect", onDisconnect, Palette.redText)
    },
) {
    Group {
        ListRow("Removed from this phone", { Icon(Icons.key, 20.dp, Palette.muted) }) { Detail("The link, the key, saved numbers and history") }
        ListRow("Not touched", { Icon(Icons.laptop, 20.dp, Palette.muted) }) { Detail("The laptop, your accounts and the cloud backup") }
    }
}

/** A row of a list where exactly one is chosen. */
@Composable
internal fun ChoiceMark(on: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    AnimatedVisibility(on, enter = scaleIn(Motion.glide(), 0.5f) + fadeIn(), exit = fadeOut(tween(100))) { Icon(Icons.check, 18.dp, Palette.text) }
}
