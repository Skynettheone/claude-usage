package dev.owner.claudeusage.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.owner.claudeusage.domain.Account
import dev.owner.claudeusage.domain.Attention
import dev.owner.claudeusage.domain.CloudBackup
import dev.owner.claudeusage.domain.Event
import dev.owner.claudeusage.domain.LimitKind
import dev.owner.claudeusage.domain.Source
import dev.owner.claudeusage.domain.formatMoment
import dev.owner.claudeusage.domain.formatReset
import dev.owner.claudeusage.domain.pointsAhead
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Palette
import kotlinx.datetime.TimeZone
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Instant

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
    if (email == null) "Sign in to it again with cswap login on the laptop." else "On the laptop, run cswap login $email"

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

/** The one line under an account's bars, when there is something to say. [laptopOff] is when old numbers matter. */
class Note(val text: String, val color: Color, val opensCloud: Boolean = false)

fun note(a: Account, laptopOff: Boolean, now: Instant): Note? {
    val expires = a.loginExpiresAt
    val ahead = a.limits.sevenDay?.let(::pointsAhead)
    return when {
        expires != null && expires <= now -> Note("Login expired, so these numbers are old", Palette.redText)
        a.cloudBackup == CloudBackup.TokenInvalid -> Note("Cloud backup needs a new token", Palette.amberText, true)
        laptopOff && a.source == Source.Laptop && a.cloudBackup == CloudBackup.None ->
            Note("No cloud backup, last laptop numbers", Palette.amberText, true)
        ahead != null -> Note("7d is $ahead points ahead of pace", Palette.amberText)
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
