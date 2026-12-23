package io.github.skynettheone.gauge.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.Attention
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.Event
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.bestAccount
import io.github.skynettheone.gauge.domain.formatMoment
import io.github.skynettheone.gauge.domain.formatReset
import io.github.skynettheone.gauge.domain.isUsable
import io.github.skynettheone.gauge.domain.pointsAhead
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Palette
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** How an alert or a past event reads, wherever it is shown. */
class Wording(val icon: ImageVector, val tint: Color, val title: String, val text: String = "")

/** [best] is the account to switch to, when there is a better one. */
fun Attention.wording(best: String?, now: Instant, zone: TimeZone): Wording = when (this) {
    is Attention.LoginExpired -> Wording(
        Icons.key, Palette.redText, "$alias login expired",
        "Its numbers stopped updating ${formatMoment(at, now, zone).inSentence()}. ${signIn(email)}",
    )
    is Attention.LoginExpiring -> Wording(
        Icons.key, Palette.amberText, "$alias login expires ${formatReset(at, now, zone)}", signIn(email),
    )
    is Attention.RunsOut -> Wording(
        Icons.warning, Palette.amberText,
        at?.let { "$alias runs out ~${formatReset(it, now, zone)}" } ?: "$alias is running out early",
        "7d is at ${pct.roundToInt()}%${resetsAt?.let { " with ${longSpan(it - now)} left" }.orEmpty()}." +
            best?.let { " Switch heavy work to $it." }.orEmpty(),
    )
    is Attention.NeedsToken -> Wording(
        Icons.cloud, Palette.amberText, "$alias needs a new backup token",
        "The cloud can't check this account while the laptop is off.",
    )
}

private fun signIn(email: String?) =
    if (email == null) "Sign in to it again with `cswap login` on the laptop." else "On the laptop, run\n`cswap login $email`"

fun Event.wording(): Wording = when (this) {
    is Event.UsableAgain -> Wording(Icons.fresh, Palette.greenText, "$alias was usable again")
    is Event.Past90 -> Wording(Icons.percent, Palette.redText, "$alias passed 90% of ${kind.label}")
    is Event.RunningOutEarly -> Wording(Icons.trend, Palette.amberText, "$alias started running out early")
    is Event.LoginExpiring -> Wording(Icons.key, Palette.amberText, "$alias login was about to expire")
    is Event.Reset -> Wording(Icons.clock, Palette.muted, "$alias ${kind.label} reset")
    is Event.SourceChanged ->
        if (to == Source.Cloud) Wording(Icons.cloud, Palette.blueText, "Cloud backup took over")
        else Wording(Icons.laptop, Palette.muted, "The laptop was back")
    is Event.TokenRejected -> Wording(Icons.cloud, Palette.amberText, "$alias backup token was refused")
}

/** What a notification says about one event, or null for those that only go in the history. */
fun Event.notification(snapshot: UsageSnapshot, now: Instant, zone: TimeZone): Wording? {
    fun left(alias: String, kind: LimitKind?): String? {
        val limit = kind?.let { k -> snapshot.accounts.find { it.alias == alias }?.limits?.get(k) } ?: return null
        val until = limit.resetsAt?.takeIf { it > now }?.let { " until ${formatReset(it, now, zone)}" }.orEmpty()
        return "${(100 - limit.pct).coerceAtLeast(0.0).roundToInt()}% left$until."
    }
    val words = wording()
    return when (this) {
        is Event.UsableAgain -> Wording(
            words.icon, words.tint, "$alias is fresh again", listOfNotNull(kind?.let { "${it.label} reset." }, left(alias, kind)).joinToString(" "),
        )
        is Event.Past90 -> Wording(words.icon, words.tint, "$alias passed 90% of ${kind.label}", left(alias, kind).orEmpty())
        is Event.RunningOutEarly -> {
            val best = bestAccount(snapshot.accounts, now)?.alias?.takeIf { it != alias }
            Wording(
                words.icon, words.tint, outAt?.takeIf { it > now }?.let { "$alias will run out ~${formatReset(it, now, zone)}" } ?: "$alias is running out early",
                "7d is at ${pct.roundToInt()}%${resetsAt?.let { " with ${longSpan(it - now)} left" }.orEmpty()}." +
                    best?.let { " $it has the most room." }.orEmpty(),
            )
        }
        is Event.LoginExpiring -> Wording(
            words.icon, words.tint, "$alias login expires in ${longSpan(expiresAt - now)}", signIn(snapshot.accounts.find { it.alias == alias }?.email).replace("`", "").replace("\n", " "),
        )
        is Event.Reset, is Event.SourceChanged, is Event.TokenRejected -> null
    }
}

/** Whose event it is, for the screen a tap opens. */
val Event.alias: String?
    get() = when (this) {
        is Event.UsableAgain -> alias
        is Event.Past90 -> alias
        is Event.RunningOutEarly -> alias
        is Event.LoginExpiring -> alias
        is Event.Reset -> alias
        is Event.TokenRejected -> alias
        is Event.SourceChanged -> null
    }

/** The line at the foot of an account's card: the first thing worth saying. [laptopOff] is when old numbers matter. */
class Note(val text: String, val color: Color, val icon: ImageVector = Icons.warning, val opensCloud: Boolean = false)

fun note(a: Account, laptopOff: Boolean, now: Instant): Note? {
    val expires = a.loginExpiresAt
    val ahead = a.limits.sevenDay?.let(::pointsAhead)
    return when {
        expires != null && expires <= now -> Note("Login expired, so these numbers are old", Palette.redText)
        a.cloudBackup == CloudBackup.TokenInvalid -> Note("Cloud backup needs a new token", Palette.amberText, opensCloud = true)
        laptopOff && a.source == Source.Laptop && a.cloudBackup == CloudBackup.None ->
            Note("Last numbers from the laptop", Palette.muted, Icons.laptop)
        ahead != null -> Note("7d is $ahead points ahead of pace", Palette.amberText)
        a.limits.fiveHour == null && a.limits.sevenDay != null -> Note("No 5h limit on this plan", Palette.muted, Icons.info)
        a.limits.sevenDay?.expectedPct != null && isUsable(a, now) -> Note("On pace on every limit", Palette.muted, Icons.trend)
        else -> null
    }
}

/** "5 days", "1 day", "3 hours", "20 minutes". */
fun longSpan(span: Duration): String {
    fun count(n: Long, unit: String) = "$n $unit${if (n == 1L) "" else "s"}"
    return when {
        span.inWholeDays > 0 -> count(span.inWholeDays, "day")
        span.inWholeHours > 0 -> count(span.inWholeHours, "hour")
        else -> count(span.inWholeMinutes.coerceAtLeast(1), "minute")
    }
}

/** "Today, 09:26" as it reads mid-sentence: "today at 09:26". */
fun String.inSentence(): String = replace(", ", " at ").let { text ->
    if (listOf("Today", "Tomorrow", "Yesterday").any(text::startsWith)) text.replaceFirstChar(Char::lowercase) else "on $text"
}

val LimitKind.longLabel get() = when (this) {
    LimitKind.FiveHour -> "5 hours"
    LimitKind.SevenDay -> "7 days"
    LimitKind.Fable -> "Fable"
}

/** An account's name as PowerShell needs it typed. In "work #2" it would take #2 for a comment. */
internal fun typed(alias: String): String =
    if (Regex("""[A-Za-z0-9][A-Za-z0-9._@+-]*""").matches(alias)) alias else "'${alias.replace("'", "''")}'"
