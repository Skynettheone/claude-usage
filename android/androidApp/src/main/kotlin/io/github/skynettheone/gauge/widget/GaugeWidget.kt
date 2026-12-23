package io.github.skynettheone.gauge.widget

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.skynettheone.gauge.GaugeApplication
import io.github.skynettheone.gauge.MainActivity
import io.github.skynettheone.gauge.R
import io.github.skynettheone.gauge.data.CachedSnapshot
import io.github.skynettheone.gauge.data.WidgetPrefs
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.Glance
import io.github.skynettheone.gauge.domain.Level
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.WidgetShape
import io.github.skynettheone.gauge.domain.bestAccount
import io.github.skynettheone.gauge.domain.formatReset
import io.github.skynettheone.gauge.domain.formatSpan
import io.github.skynettheone.gauge.domain.glance
import io.github.skynettheone.gauge.domain.isStale
import io.github.skynettheone.gauge.domain.level
import io.github.skynettheone.gauge.domain.nextToFree
import io.github.skynettheone.gauge.domain.orderAccounts
import io.github.skynettheone.gauge.domain.upcoming
import io.github.skynettheone.gauge.domain.widgetShape
import io.github.skynettheone.gauge.notify.Notifier
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.theme.WidgetLook
import io.github.skynettheone.gauge.work.RefreshWorker
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class GaugeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = GaugeWidget()
}

/** Fetches new numbers from a tap on the widget. */
class RefreshTap : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        // One tap is enough until its numbers are in.
        if (!(context.applicationContext as GaugeApplication).updating.compareAndSet(false, true)) return
        GaugeWidget().update(context, glanceId)
        RefreshWorker.now(context)
    }
}

private val Quiet = WidgetLook.quiet
private val Dim = Color(0xFFA8A8AD)

/** The compact, medium and large layouts, and what lies between and beyond them: from one row of the home screen to all of it. */
class GaugeWidget : GlanceAppWidget() {
    // The real size, because the bars are drawn to measure.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as GaugeApplication
        app.repository.load()
        app.settings.load()
        val pairedAtStart = app.repository.isPaired()
        provideContent {
            val cached by app.repository.cached.collectAsState()
            val settings by app.settings.settings.collectAsState()
            val updating by app.updating.collectAsState()
            // Asked again when the numbers come or go, because this runs on through pairing and disconnecting.
            val paired by produceState(pairedAtStart, cached) { value = app.repository.isPaired() }
            Frame(cached, settings.widget, paired || cached != null, updating, Clock.System.now())
        }
    }
}

/** What every part of one widget needs to know. [scale] is how much bigger than normal its text is. [wide] and [room] are the space inside its edges and under its title. */
private class Look(val prefs: WidgetPrefs, val scale: Float, val wide: Dp, val room: Dp, val now: Instant, val zone: TimeZone) {
    fun shown(a: Account) = glance(a, prefs.showUsed, now, zone)
}

private val LocalScale = compositionLocalOf { 1f }

@Composable
internal fun Frame(cached: CachedSnapshot?, prefs: WidgetPrefs, paired: Boolean, updating: Boolean, now: Instant) {
    val zone = TimeZone.currentSystemDefault()
    val all = cached?.snapshot?.accounts.orEmpty()
    val shown = orderAccounts(all, prefs.mode, prefs.hidden, now)
    val size = LocalSize.current
    val slim = size.width < 230.dp
    // One row of the home screen has no height to spare for a title.
    val low = size.height < 110.dp
    val side = if (slim) 14.dp else 18.dp
    val edge = if (low) 10.dp else if (slim) 14.dp else 16.dp
    val header = prefs.showHeader && !low
    // The phone's own font size makes the text bigger too.
    val scale = prefs.textSize / 100f * LocalContext.current.resources.configuration.fontScale
    val title = if (header) 24.dp * scale + 12.dp else 0.dp
    val look = Look(prefs, scale, size.width - side * 2, size.height - edge * 2 - title, now, zone)
    CompositionLocalProvider(LocalScale provides prefs.textSize / 100f) {
        Column(
            GlanceModifier.fillMaxSize().appWidgetBackground().background(WidgetLook.card(prefs.opacity)).cornerRadius(28.dp)
                .padding(horizontal = side, vertical = edge),
        ) {
            if (header) {
                Header(all, cached, updating, look)
                Spacer(GlanceModifier.height(12.dp))
            }
            when {
                !paired -> Message("Connect to your laptop", "Tap to pair this phone.")
                cached == null -> Message("No numbers yet", "They arrive with the next refresh.")
                all.isEmpty() -> Message("No accounts yet", "Add one in cswap on the laptop.")
                shown.isEmpty() -> Message("Every account is switched off", "Tap to choose which ones to show.", settings = true)
                else -> when (shape(shown, look)) {
                    WidgetShape.Lines -> Lines(leaderFirst(shown, look), look, look.room, look.wide)
                    WidgetShape.Narrow -> Narrow(shown, look)
                    WidgetShape.Compact -> Compact(shown, look)
                    WidgetShape.Tiles -> Tiles(shown, look)
                    WidgetShape.Every -> Every(cached.snapshot.copy(accounts = shown), look)
                }
            }
        }
    }
}

/** The name opens the app. The time of the reading, opposite, fetches a new one. */
@Composable
private fun Header(accounts: List<Account>, cached: CachedSnapshot?, updating: Boolean, look: Look) =
    Row(GlanceModifier.fillMaxWidth().height(24.dp * look.scale), verticalAlignment = Alignment.CenterVertically) {
        Row(GlanceModifier.defaultWeight().fillMaxHeight().clickable(open()), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.drawable.ic_spark), null, GlanceModifier.size(18.dp))
            // A narrow widget has no room for the name beside the time.
            if (look.wide >= 230.dp * look.scale) Words("Claude Usage", 15.sp, Palette.text, FontWeight.Bold, GlanceModifier.padding(start = 8.dp))
        }
        val newest = accounts.filter { it.fetchedAt != null }.maxByOrNull { it.fetchedAt!! }
        val at = newest?.fetchedAt ?: cached?.fetchedLocallyAt
        if (at != null) {
            val cloud = newest?.source == Source.Cloud
            val color = if (isStale(at, look.now)) Palette.amberText else if (cloud) Palette.blueText else Quiet
            Row(GlanceModifier.fillMaxHeight().clickable(actionRunCallback<RefreshTap>()), verticalAlignment = Alignment.CenterVertically) {
                Mark(if (cloud) R.drawable.ic_cloud else R.drawable.ic_laptop, 14.dp, color, if (cloud) "From cloud backup" else "From laptop")
                // A clock time stays true until the next redraw, which "2 min ago" would not.
                val age = if (updating) "updating…" else if (look.now - at > 1.hours) "${formatSpan(look.now - at)} old" else formatReset(at, at, look.zone)
                Words(age, 12.sp, color, modifier = GlanceModifier.padding(horizontal = 5.dp))
                Mark(R.drawable.ic_refresh, 14.dp, color, "Refresh")
            }
        }
    }

/** The account to put first: the best one, or with every account full, the one that frees up first. */
private fun leader(accounts: List<Account>, look: Look) =
    if (look.prefs.showBest) bestAccount(accounts, look.now) ?: nextToFree(accounts, look.now)?.first else null

private fun leaderFirst(accounts: List<Account>, look: Look): List<Account> {
    val first = leader(accounts, look)
    return listOfNotNull(first) + accounts.filter { it != first }
}

@Composable
private fun Hero(a: Account, look: Look, modifier: GlanceModifier) {
    val g = look.shown(a)
    val quiet = if (g.blocked) Quiet else Palette.greenNote
    Column(
        modifier.background(if (g.blocked) WidgetLook.tile else WidgetLook.best(look.prefs.opacity)).cornerRadius(18.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp).clickable(open(a.alias)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!g.blocked) Mark(R.drawable.ic_check, 13.dp, quiet)
            Words(if (g.blocked) "Next free" else "Best now", 12.sp, quiet, modifier = GlanceModifier.padding(start = if (g.blocked) 0.dp else 6.dp))
        }
        Spacer(GlanceModifier.defaultWeight())
        Words(g.number, 28.sp, if (g.blocked) Palette.text else Palette.greenText, FontWeight.Bold)
        Words(g.alias, 12.sp, quiet)
    }
}

/** Two or three columns of the home screen: the leader on top, the others under it when there is height for them. */
@Composable
private fun Narrow(accounts: List<Account>, look: Look) {
    val first = leader(accounts, look)
    val rest = accounts.filter { it != first }
    val high = maxOf(26.dp + 72.dp * look.scale, look.room / 3)
    val under = look.room - high - 8.dp
    when {
        first == null -> Lines(accounts, look, look.room, look.wide)
        rest.isEmpty() || under < 24.dp * look.scale -> Hero(first, look, GlanceModifier.fillMaxSize())
        else -> Column(GlanceModifier.fillMaxSize()) {
            Hero(first, look, GlanceModifier.fillMaxWidth().height(high))
            Spacer(GlanceModifier.height(8.dp))
            // Rows spread out, but not so far that they stop reading as a list.
            val tall = minOf(under, 64.dp * look.scale * rest.size)
            Box(GlanceModifier.fillMaxWidth().height(tall)) { Lines(rest, look, tall, look.wide) }
        }
    }
}

@Composable
private fun Compact(accounts: List<Account>, look: Look) {
    val first = leader(accounts, look)
    val rest = accounts.filter { it != first }
    val part = 118.dp * look.scale
    when {
        first == null -> Lines(accounts, look, look.room, look.wide)
        rest.isEmpty() -> Hero(first, look, GlanceModifier.fillMaxSize())
        else -> Row(GlanceModifier.fillMaxSize()) {
            Hero(first, look, GlanceModifier.width(part).fillMaxHeight())
            Spacer(GlanceModifier.width(14.dp))
            Lines(rest, look, look.room, look.wide - part - 14.dp)
        }
    }
}

/** As many accounts as fit in [room], in two columns when one is too short and there is width for it. None is cut in half. */
@Composable
private fun Lines(accounts: List<Account>, look: Look, room: Dp, wide: Dp) {
    val k = look.scale
    // Android draws at most ten things in one column.
    val fit = (room / (21.dp * k)).toInt().coerceIn(1, 10)
    val two = accounts.size > fit && wide >= 290.dp * k
    val spots = if (two) fit * 2 else fit
    val lines = if (accounts.size > spots && spots > 1) accounts.take(spots - 1) else accounts.take(spots)
    // A single spot goes to an account, with no room to count the others.
    val more = if (spots > 1) accounts.size - lines.size else 0
    if (!two) return LineColumn(lines, more, look, wide, GlanceModifier.fillMaxSize())
    val gap = 18.dp
    val part = (wide - gap) / 2
    Row(GlanceModifier.fillMaxSize()) {
        LineColumn(lines.take(fit), 0, look, part, GlanceModifier.width(part).fillMaxHeight(), fit)
        Spacer(GlanceModifier.width(gap))
        LineColumn(lines.drop(fit), more, look, part, GlanceModifier.width(part).fillMaxHeight(), fit)
    }
}

/** [rows] keeps two columns level when one holds fewer accounts. */
@Composable
private fun LineColumn(accounts: List<Account>, more: Int, look: Look, wide: Dp, modifier: GlanceModifier, rows: Int = 0) =
    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        accounts.forEach { Line(look.shown(it), GlanceModifier.defaultWeight(), whole = wide >= 170.dp * look.scale) }
        if (more > 0) {
            Box(GlanceModifier.defaultWeight().fillMaxWidth().clickable(open()), Alignment.CenterStart) { Words(if (wide >= 120.dp * look.scale) "$more more in the app" else "$more more", 12.sp, Quiet) }
        }
        repeat(rows - accounts.size - (if (more > 0) 1 else 0)) { Spacer(GlanceModifier.defaultWeight()) }
    }

@Composable
private fun Line(g: Glance, modifier: GlanceModifier, whole: Boolean) =
    Row(modifier.fillMaxWidth().clickable(open(g.alias)), verticalAlignment = Alignment.CenterVertically) {
        Dot(g.level)
        Words(g.alias, 13.sp, if (g.blocked) Dim else Palette.text, FontWeight.Medium, GlanceModifier.defaultWeight().padding(start = 7.dp))
        if (whole) Words(g.short, 12.sp, Quiet, modifier = GlanceModifier.padding(horizontal = 6.dp))
        Words(g.number, 14.sp, g.color, FontWeight.Medium)
    }

/**
 * One tile per account. The rows that fit share the whole height; the others are reached by scrolling.
 * A low tile has the time beside the number, or leaves it out when it is narrow as well.
 */
@Composable
private fun Tiles(accounts: List<Account>, look: Look) {
    val gap = 10.dp
    val rows = accounts.chunked(if (look.wide >= 480.dp * look.scale) 3 else 2)
    val seen = ((look.room + gap) / (36.dp + 55.dp * look.scale + gap)).toInt().coerceIn(1, rows.size)
    // A hair less than the whole height, because sizes are rounded up to pixels.
    val high = (look.room + gap - 1.dp) / seen - gap
    val best = if (look.prefs.showBest) bestAccount(accounts, look.now) else null
    LazyColumn(GlanceModifier.fillMaxSize()) {
        items(rows.size) { i ->
            val row = rows[i]
            Column {
                Row(GlanceModifier.fillMaxWidth()) {
                    row.forEachIndexed { j, a ->
                        if (j > 0) Spacer(GlanceModifier.width(gap))
                        // A last account on its own takes the whole row.
                        Tile(look.shown(a), (look.wide - gap * (row.size - 1)) / row.size, high, a == best, look)
                    }
                }
                if (i < rows.lastIndex) Spacer(GlanceModifier.height(gap))
            }
        }
    }
}

@Composable
private fun Tile(g: Glance, wide: Dp, high: Dp, best: Boolean, look: Look) = Column(
    GlanceModifier.size(wide, high).background(if (best) WidgetLook.best(look.prefs.opacity) else WidgetLook.tile).cornerRadius(18.dp)
        .padding(horizontal = 14.dp, vertical = 12.dp).clickable(open(g.alias)),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(g.level)
        Words(g.alias, 13.sp, if (g.blocked) Dim else Palette.text, FontWeight.Medium, GlanceModifier.padding(start = 7.dp))
    }
    Spacer(GlanceModifier.defaultWeight())
    val tall = high >= 41.dp + 72.dp * look.scale
    val color = if (g.runsOut) Palette.amberText else if (g.level == Level.Green && !g.blocked) Palette.greenNote else Quiet
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Words(g.number, 26.sp, g.color, FontWeight.Bold)
        if (g.unit.isNotEmpty()) Words(g.unit, 12.sp, Quiet, modifier = GlanceModifier.padding(start = 5.dp, bottom = 4.dp))
        if (!tall && wide >= 28.dp + 150.dp * look.scale) {
            Words(g.short, 12.sp, color, modifier = GlanceModifier.defaultWeight().padding(bottom = 4.dp), align = TextAlign.End)
        }
    }
    Spacer(GlanceModifier.height(5.dp))
    Bar(g.used, wide - 28.dp)
    if (tall) Words(g.change, 12.sp, color, modifier = GlanceModifier.padding(top = 5.dp))
}

private fun shape(accounts: List<Account>, look: Look): WidgetShape {
    // Padding stays as it is when the text gets smaller.
    val k = maxOf(look.scale, 1f)
    return widgetShape(look.wide / look.scale / 1.dp, look.room / k / 1.dp, everyHeight(accounts, look) / k / 1.dp, look.prefs.layout)
}

private fun limits(accounts: List<Account>) = accounts.sumOf { a -> LimitKind.entries.count { a.limits[it] != null } }

/** What [Every] needs at its tightest. */
private fun everyHeight(accounts: List<Account>, look: Look): Dp {
    val best = look.prefs.showBest && bestAccount(accounts, look.now) != null
    return (if (best) 23.dp + 19.dp * look.scale else 0.dp) + (23.dp + 20.dp * look.scale) * accounts.size + 22.dp * look.scale * limits(accounts)
}

/** Every limit of every account. Height left over shows what resets next, then loosens the rows, so a full screen is filled. */
@Composable
private fun Every(snapshot: UsageSnapshot, look: Look) {
    val accounts = snapshot.accounts
    val k = look.scale
    val best = if (look.prefs.showBest) bestAccount(accounts, look.now) else null
    var spare = look.room - everyHeight(accounts, look)
    val soon = upcoming(snapshot, look.now).take(((spare - 34.dp * k) / (24.dp * k)).toInt().coerceIn(0, 5))
    if (soon.isNotEmpty()) spare -= 34.dp * k + 24.dp * k * soon.size
    val loose = (spare / (limits(accounts) + 2 * accounts.size)).coerceIn(0.dp, 9.dp)
    LazyColumn(GlanceModifier.fillMaxSize()) {
        if (best != null) item {
            val g = look.shown(best)
            Column {
                Row(
                    GlanceModifier.fillMaxWidth().background(WidgetLook.best(look.prefs.opacity)).cornerRadius(14.dp)
                        .padding(horizontal = 12.dp, vertical = 9.dp).clickable(open(best.alias)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Mark(R.drawable.ic_check, 14.dp, Palette.greenText)
                    Words("Best now: ${best.alias}", 13.sp, Palette.greenText, FontWeight.Medium, GlanceModifier.defaultWeight().padding(start = 7.dp))
                    Words("${g.number} ${g.unit}", 13.sp, Palette.greenNote)
                }
                Spacer(GlanceModifier.height(4.dp))
            }
        }
        items(accounts.size) { Whole(accounts[it], look, loose, it > 0) }
        if (soon.isNotEmpty()) item {
            Column(GlanceModifier.fillMaxWidth()) {
                Hairline()
                Words("Coming up", 12.sp, Quiet, modifier = GlanceModifier.padding(top = 9.dp, bottom = 4.dp))
                soon.forEach { next ->
                    Row(GlanceModifier.fillMaxWidth().height(24.dp * k).clickable(open(next.alias)), verticalAlignment = Alignment.CenterVertically) {
                        val what = next.kind?.let { "${it.label} resets" } ?: "usable again"
                        Words("${next.alias} $what", 13.sp, Palette.text, modifier = GlanceModifier.defaultWeight())
                        Words(formatReset(next.at, look.now, look.zone), 12.sp, if (next.kind == null) Palette.greenText else Quiet)
                    }
                }
            }
        }
    }
}

/** One account with every limit. */
@Composable
private fun Whole(a: Account, look: Look, loose: Dp, line: Boolean) {
    val g = look.shown(a)
    val k = look.scale
    Column(GlanceModifier.fillMaxWidth().clickable(open(a.alias))) {
        if (line) Hairline()
        Row(GlanceModifier.fillMaxWidth().padding(top = 10.dp + loose, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(g.level)
            val ink = if (g.blocked) Dim else Palette.text
            // About 8dp a letter. A name that would push the number out, such as an email, is cut short and takes the plan's place.
            if (8.dp * k * a.alias.length > look.wide - 150.dp * k) {
                Words(a.alias, 14.sp, ink, FontWeight.Bold, GlanceModifier.defaultWeight().padding(horizontal = 7.dp))
            } else {
                Words(a.alias, 14.sp, ink, FontWeight.Bold, GlanceModifier.padding(start = 7.dp))
                Words(a.plan.orEmpty(), 12.sp, Quiet, modifier = GlanceModifier.defaultWeight().padding(horizontal = 7.dp))
            }
            val state = when {
                g.blocked && g.short.isNotEmpty() -> "back ${g.short}"
                g.runsOut -> g.short
                else -> "${g.number} ${g.unit}"
            }
            Words(state, 12.sp, g.color, FontWeight.Medium)
        }
        LimitKind.entries.forEach { kind ->
            val limit = a.limits[kind] ?: return@forEach
            val resets = formatReset(limit.resetsAt, look.now, look.zone).let { if (it == "probably reset") "reset?" else it }
            val color = if (limit.pct <= 0) Quiet else Palette.text
            Row(GlanceModifier.fillMaxWidth().height(22.dp * k + loose), verticalAlignment = Alignment.CenterVertically) {
                Words(kind.label, 12.sp, Quiet, modifier = GlanceModifier.width(44.dp * k))
                Bar(limit.pct, look.wide - 142.dp * k)
                Words("${limit.pct.roundToInt()}%", 12.sp, color, FontWeight.Medium, GlanceModifier.width(44.dp * k), TextAlign.End)
                Words(resets, 12.sp, Quiet, modifier = GlanceModifier.width(54.dp * k), align = TextAlign.End)
            }
        }
        Spacer(GlanceModifier.height(8.dp + loose))
    }
}

@Composable
private fun Hairline() = Box(GlanceModifier.fillMaxWidth().height(1.dp).background(WidgetLook.track)) {}

@Composable
private fun Message(title: String, text: String, settings: Boolean = false) = Column(
    GlanceModifier.fillMaxSize().clickable(if (settings) open(settings = true) else open()),
    verticalAlignment = Alignment.CenterVertically,
) {
    Words(title, 15.sp, Palette.text, FontWeight.Medium)
    Words(text, 13.sp, Quiet, modifier = GlanceModifier.padding(top = 4.dp))
}

@Composable
private fun Bar(pct: Double, wide: Dp) = Box(GlanceModifier.width(wide).height(6.dp).background(WidgetLook.track).cornerRadius(3.dp)) {
    // Never thinner than its own round ends.
    if (pct > 0) Box(
        GlanceModifier.width((wide * (pct / 100).coerceIn(0.0, 1.0).toFloat()).coerceAtLeast(6.dp)).height(6.dp)
            .background(Palette.bar(level(pct))).cornerRadius(3.dp),
    ) {}
}

@Composable
private fun Dot(level: Level) = Box(GlanceModifier.size(8.dp).background(Palette.bar(level)).cornerRadius(4.dp)) {}

@Composable
private fun Mark(@DrawableRes icon: Int, size: Dp, color: Color, says: String? = null) =
    Image(ImageProvider(icon), says, GlanceModifier.size(size), colorFilter = ColorFilter.tint(ColorProvider(color)))

@Composable
private fun Words(
    text: String,
    size: TextUnit,
    color: Color,
    weight: FontWeight = FontWeight.Normal,
    modifier: GlanceModifier = GlanceModifier,
    align: TextAlign = TextAlign.Start,
) = Text(text, modifier, TextStyle(ColorProvider(color), size * LocalScale.current, weight, textAlign = align), maxLines = 1)

private val Glance.color
    get() = when {
        blocked -> Dim
        level == Level.Green -> Palette.greenText
        level == Level.Amber -> Palette.amberText
        else -> Palette.redText
    }

@Composable
private fun open(alias: String = "", settings: Boolean = false) = actionStartActivity(
    Intent(LocalContext.current, MainActivity::class.java)
        // Makes each account's tap its own, because Android tells them apart by the action and not by the extra.
        .setAction("open $alias $settings").putExtra(Notifier.ALIAS, alias).putExtra(MainActivity.WIDGET_SETTINGS, settings)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
)
