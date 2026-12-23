package io.github.skynettheone.gauge.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.skynettheone.gauge.data.AppSettings
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.NotifyKind
import io.github.skynettheone.gauge.domain.QuietHours
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.formatAge
import io.github.skynettheone.gauge.domain.formatSpan
import io.github.skynettheone.gauge.domain.laptopOffFor
import io.github.skynettheone.gauge.ui.PhoneState
import io.github.skynettheone.gauge.ui.components.Card
import io.github.skynettheone.gauge.ui.components.CodeBlock
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.Notice
import io.github.skynettheone.gauge.ui.components.Page
import io.github.skynettheone.gauge.ui.components.SectionTitle
import io.github.skynettheone.gauge.ui.components.SwitchRow
import io.github.skynettheone.gauge.ui.components.Value
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Motion
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.typed
import kotlin.time.Instant
import kotlinx.datetime.LocalTime

val NIGHT = QuietHours(LocalTime(0, 0), LocalTime(7, 0))

/** Where a tap on the Settings screen leads. */
class SettingsActions(
    val cloud: () -> Unit = {},
    val widgets: () -> Unit = {},
    val order: () -> Unit = {},
    val pair: () -> Unit = {},
    val disconnect: () -> Unit = {},
    val log: () -> Unit = {},
    val allowNotifications: () -> Unit = {},
    val allowBackground: () -> Unit = {},
    val testNotification: () -> Unit = {},
    val help: () -> Unit = {},
    val privacy: () -> Unit = {},
    val about: () -> Unit = {},
)

/** [problems] is how many failures the activity log holds, and [update] a newer version of the app. */
@Composable
fun SettingsScreen(
    snapshot: UsageSnapshot?,
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    actions: SettingsActions,
    now: Instant,
    phone: PhoneState = PhoneState(),
    problems: Int = 0,
    version: String = "",
    update: String? = null,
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
            val ready = accounts.count { it.cloudBackup == CloudBackup.Ready }
            Value(if (ready == 0) "Off" else "$ready of ${accounts.size}", chevron = true)
        }) { Detail("Optional, for when the laptop is off") }
        if (phone.runsInBackground) {
            ListRow("Refresh phone", { Icon(Icons.refresh, 20.dp, Palette.muted) }, trailing = { Value("Every 15 min") })
        } else {
            ListRow(
                "Refresh phone", { Icon(Icons.battery, 20.dp, Palette.amberText) },
                onClick = actions.allowBackground, trailing = { Value("Allow", Palette.amberText, true) },
            ) { Detail("Battery saving can stop it while the app is closed") }
        }
    }

    SectionTitle("Notify me when")
    Group {
        val notify = settings.notify
        if (!phone.canNotify) {
            ListRow(
                "Notifications are off", { Icon(Icons.bell, 20.dp, Palette.amberText) },
                onClick = actions.allowNotifications, trailing = { Value("Allow", Palette.amberText, true) },
            ) { Detail("Android is blocking them for this app") }
        }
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

    SectionTitle("App and widget")
    Group {
        val widget = settings.widget
        ListRow("Widget", { Icon(Icons.widget, 20.dp, Palette.muted) }, onClick = actions.widgets, detail = {
            Detail("Look, layout and accounts")
        }, trailing = {
            val shown = accounts.count { it.alias !in widget.hidden }
            Value(if (shown == accounts.size) "All $shown" else "$shown of ${accounts.size}", chevron = true)
        })
        ListRow("Account order", { Icon(Icons.order, 20.dp, Palette.muted) }, onClick = actions.order, detail = {
            Detail(if (widget.ownOrder) "My order" else "Most usable first")
        }, trailing = { Value("", chevron = true) })
        ListRow(
            "Numbers show", { Icon(Icons.percent, 20.dp, Palette.muted) },
            modifier = Modifier.clickable(null, null, role = Role.Button) {
                onChange { it.copy(widget = it.widget.copy(showUsed = !it.widget.showUsed)) }
            },
            trailing = { Value(if (widget.showUsed) "% used" else "% left", Palette.text) },
        ) { Detail("Tap to switch") }
    }

    SectionTitle("Developer")
    Group {
        ListRow("Activity log", { Icon(Icons.log, 20.dp, Palette.muted) }, onClick = actions.log, trailing = {
            if (problems > 0) Value("$problems problem${if (problems == 1) "" else "s"}", Palette.amberText, true) else Value("", chevron = true)
        }) { Detail("Refreshes, notifications and dismissed alerts") }
        ListRow("Send a test notification", { Icon(Icons.bell, 20.dp, Palette.muted) }, onClick = actions.testNotification) {
            Detail("Shows what one looks like on this phone")
        }
    }

    SectionTitle("Connection")
    Group {
        ListRow("Pair again", { Icon(Icons.link, 20.dp, Palette.muted) }, onClick = actions.pair, trailing = { Value("", chevron = true) })
        ListRow("Disconnect this phone", { Icon(Icons.unlink, 20.dp, Palette.redText) }, Palette.redText, onClick = actions.disconnect)
    }

    SectionTitle("About")
    Group {
        ListRow("Help", { Icon(Icons.info, 20.dp, Palette.muted) }, onClick = actions.help, trailing = { Value("", chevron = true) })
        ListRow("Privacy", { Icon(Icons.shield, 20.dp, Palette.muted) }, onClick = actions.privacy, trailing = { Value("", chevron = true) })
        ListRow("About this app", { Icon(Icons.gauge, 20.dp, Palette.muted) }, onClick = actions.about, trailing = {
            if (update != null) Value("$update available", Palette.greenText, true) else Value(version, chevron = true)
        })
    }
}

private val NOTIFY_ROWS by lazy {
    listOf(
        NotifyKind.UsableAgain to Triple("Usable again", "A 5h or 7d limit resets", Icons.fresh),
        NotifyKind.Past90 to Triple("Past 90%", "Any limit, once per window", Icons.percent),
        NotifyKind.RunningOut to Triple("Running out early", "7d pace, twice a day at most", Icons.trend),
        NotifyKind.LoginExpiring to Triple("Login expiring", "3 days before", Icons.key),
    )
}

/** What cloud backup is and risks, which accounts have it, and how to add or remove one. */
@Composable
fun CloudScreen(accounts: List<Account>, now: Instant) = Page(
    "Cloud backup",
    below = {
        Label(
            "Optional. When the laptop has been quiet for 25 minutes, your Worker checks the accounts you gave a token.",
            15.sp, Modifier.padding(top = 4.dp), color = Palette.muted, lineHeight = 1.5.em,
        )
    },
) {
    Box(Modifier.padding(top = 24.dp)) {
        Notice(
            Icons.warning, Palette.amberText, "Use it at your own risk",
            "It uses each account's own Claude token outside Claude Code. Anthropic says those are only for Claude Code and its own apps, " +
                "and that it can enforce this without notice, so an account could be restricted. " +
                "Without cloud backup, you still see the laptop's last numbers.",
        )
    }
    SectionTitle("Accounts")
    if (accounts.isEmpty()) Card { Detail("Accounts added in cswap on the laptop appear here.") }
    else Group {
        accounts.forEach { a ->
            val ready = a.cloudBackup == CloudBackup.Ready
            ListRow(a.alias, { Icon(Icons.cloud, 20.dp, if (ready) Palette.blueText else Palette.faint) }, trailing = {
                when (a.cloudBackup) {
                    CloudBackup.Ready -> Value("Ready", Palette.greenText)
                    CloudBackup.None -> Value("Off")
                    CloudBackup.TokenInvalid -> Value("Refused", Palette.amberText)
                }
            }) {
                val at = a.fetchedAt
                if (a.cloudBackup != CloudBackup.None) Detail(
                    when {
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
        SectionTitle(if (missing.size == 1) "Turn it on for ${missing.single().alias}" else "Turn it on")
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail("On the laptop, run this and sign in to the account in the browser:")
                CodeBlock(listOf("claude setup-token"))
                Detail("Copy the token it shows. Then run this, answer y, and paste it when asked:", Palette.muted)
                CodeBlock(missing.map { "usage-widget token add ${typed(it.alias)}" })
            }
        }
    }
    val added = accounts.filter { it.cloudBackup != CloudBackup.None }
    if (added.isNotEmpty()) {
        SectionTitle("Turn it off")
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail("On the laptop, this deletes an account's token from your Worker. To cancel the token itself, revoke it in that account's settings on claude.ai.")
                CodeBlock(added.map { "usage-widget token remove ${typed(it.alias)}" })
            }
        }
    }
    Label(
        "Tokens are stored encrypted in your own Cloudflare account, never on this phone. " +
            "Removing or renaming an account in cswap deletes its token the next time the laptop sends.",
        13.sp, Modifier.padding(top = 20.dp), color = Palette.muted, lineHeight = 1.5.em,
    )
}

/** Says what goes before the pairing is forgotten. The bar holds the button that does it. */
@Composable
fun DisconnectScreen() = Page(
    "Disconnect this phone?",
    below = {
        Label(
            "The app and its widgets stop getting new numbers. You can pair again at any time.",
            15.sp, Modifier.padding(top = 4.dp), color = Palette.muted, lineHeight = 1.5.em,
        )
    },
) {
    Spacer(Modifier.height(24.dp))
    Group {
        ListRow("Removed from this phone", { Icon(Icons.key, 20.dp, Palette.muted) }) { Detail("The link, the key, saved numbers, history, the activity log and the widget's account order") }
        ListRow("Not touched", { Icon(Icons.laptop, 20.dp, Palette.muted) }) { Detail("The laptop, your accounts and the cloud backup") }
    }
}

/** A row of a list where exactly one is chosen. */
@Composable
internal fun ChoiceMark(on: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    AnimatedVisibility(on, enter = scaleIn(Motion.glide(), 0.5f) + fadeIn(), exit = fadeOut(tween(100))) { Icon(Icons.check, 18.dp, Palette.text) }
}
