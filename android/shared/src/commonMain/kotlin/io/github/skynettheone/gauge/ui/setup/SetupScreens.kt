package io.github.skynettheone.gauge.ui.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.OrderMode
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.bindingPct
import io.github.skynettheone.gauge.domain.orderAccounts
import io.github.skynettheone.gauge.ui.components.Bar
import io.github.skynettheone.gauge.ui.components.BarAction
import io.github.skynettheone.gauge.ui.components.BottomBar
import io.github.skynettheone.gauge.ui.components.Command
import io.github.skynettheone.gauge.ui.components.Detail
import io.github.skynettheone.gauge.ui.components.Group
import io.github.skynettheone.gauge.ui.components.ListRow
import io.github.skynettheone.gauge.ui.components.PrimaryButton
import io.github.skynettheone.gauge.ui.components.SecondaryButton
import io.github.skynettheone.gauge.ui.components.StatusLine
import io.github.skynettheone.gauge.ui.components.UsageMark
import io.github.skynettheone.gauge.ui.components.Value
import io.github.skynettheone.gauge.ui.theme.Heading
import io.github.skynettheone.gauge.ui.theme.Icon
import io.github.skynettheone.gauge.ui.theme.Icons
import io.github.skynettheone.gauge.ui.theme.Label
import io.github.skynettheone.gauge.ui.theme.Motion
import io.github.skynettheone.gauge.ui.theme.Palette
import io.github.skynettheone.gauge.ui.theme.textStyle
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Instant

/** The first screen. [checking] shows while a scanned code is tried against the Worker. [onGuide] is for whoever hasn't set up the laptop yet. [onCancel] is there when the phone is already paired. */
@Composable
fun ConnectScreen(
    error: String?,
    checking: Boolean,
    onScan: () -> Unit,
    onManual: () -> Unit,
    onGuide: () -> Unit = {},
    onCancel: (() -> Unit)? = null,
) = SetupPage(
    { LinkMark(if (checking) Link.Trying else Link.Open) },
    title = "Connect to\nyour laptop",
    text = "Pair once. After that the app and widgets stay current on their own.",
    status = {
        if (error != null) StatusLine(error, Palette.redText)
        StatusLine("Your Claude logins never leave the laptop.", Palette.muted, Icons.shield, Palette.greenText)
    },
    buttons = {
        PrimaryButton(if (checking) "Connecting…" else "Scan code", onScan, Icons.scan, enabled = !checking)
        SecondaryButton("Enter link and key instead", onManual)
        if (onCancel != null) SecondaryButton("Keep the current pairing", onCancel)
    },
) {
    Group {
        ListRow("On the laptop, run", { Icon(Icons.terminal, 20.dp, Palette.muted) }) { Command("usage-widget pair") }
        ListRow("Scan the code it shows", { Icon(Icons.scan, 20.dp, Palette.muted) }) {
            Detail("It carries your private link and key")
        }
        ListRow("New here?", { Icon(Icons.info, 20.dp, Palette.muted) }, onClick = onGuide, trailing = { Value("", chevron = true) }) {
            Detail("Set up the laptop and your Worker first")
        }
    }
}

private val Shade = Color(0xB308090A)
private val FrameCorner = 28.dp

/** The whole screen is the camera, darkened around the square the code goes in. The bar holds the light and the way to type instead. */
@Composable
fun ScanScreen(onManual: () -> Unit, onBack: () -> Unit, viewfinder: @Composable (torch: Boolean) -> Unit) {
    var torch by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.background)) {
        viewfinder(torch)
        val side = minOf(maxWidth - 96.dp, maxHeight * 0.42f, 320.dp)
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().weight(1f).background(Shade).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(horizontal = 32.dp).padding(bottom = 32.dp),
                Arrangement.Bottom,
                Alignment.CenterHorizontally,
            ) {
                Heading("Scan the code")
                Label(
                    "On the laptop, run this and point the phone at the code it shows.", 15.sp, Modifier.padding(top = 10.dp, bottom = 12.dp),
                    color = Palette.soft, lineHeight = 1.5.em, align = TextAlign.Center,
                )
                Command("usage-widget pair")
            }
            // Above the shade around it, which would cover half of each bracket.
            Row(Modifier.fillMaxWidth().height(side).zIndex(1f)) {
                Box(Modifier.weight(1f).fillMaxHeight().background(Shade))
                Frame(Modifier.size(side).zIndex(1f))
                Box(Modifier.weight(1f).fillMaxHeight().background(Shade))
            }
            Box(Modifier.fillMaxWidth().weight(1.15f).background(Shade))
        }
        val actions = Bar.Actions(
            "scan",
            listOf(
                BarAction(Icons.torch, "Light", on = torch) { torch = !torch },
                BarAction(Icons.keyboard, "Type it instead", onClick = onManual),
            ),
        )
        BottomBar(actions, {}, onBack, Modifier.align(Alignment.BottomCenter))
    }
}

/** The clear square, with a bracket in each corner that closes in as the camera opens. */
@Composable
private fun Frame(modifier: Modifier) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(500, easing = Motion.ease)) }
    Canvas(modifier) {
        val round = CornerRadius(FrameCorner.toPx())
        val hole = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), round)) }
        drawPath(Path().apply { op(Path().apply { addRect(Rect(Offset.Zero, size)) }, hole, PathOperation.Difference) }, Shade)
        val out = (1f - open.value) * 18.dp.toPx()
        val r = round.x
        val arm = 20.dp.toPx()
        val line = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        for ((right, down) in listOf(false to false, true to false, false to true, true to true)) {
            val sx = if (right) -1f else 1f
            val sy = if (down) -1f else 1f
            val x = if (right) size.width + out else -out
            val y = if (down) size.height + out else -out
            val bracket = Path().apply {
                moveTo(x, y + sy * (r + arm))
                lineTo(x, y + sy * r)
                quadraticTo(x, y, x + sx * r, y)
                lineTo(x + sx * (r + arm), y)
            }
            drawPath(bracket, Palette.text, open.value, line)
        }
    }
}

private enum class Link { Open, Trying, Made }

/** The laptop and the phone, and how far they are from being joined. */
@Composable
private fun LinkMark(link: Link) {
    val made = link == Link.Made
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.laptop, 30.dp, Palette.text)
        val run = if (link == Link.Trying) rememberInfiniteTransition().animateFloat(-1f, 5f, infiniteRepeatable(tween(1100, easing = LinearEasing))) else null
        val joined by animateFloatAsState(if (made) 1f else 0f, Motion.glide())
        Canvas(Modifier.size(52.dp, 6.dp)) {
            val r = 2.dp.toPx()
            for (i in 0..4) {
                val near = run?.let { (1f - abs(it.value - i)).coerceIn(0f, 1f) } ?: 0f
                val color = lerp(lerp(Palette.faint, Palette.text, near), Palette.greenText, joined)
                drawCircle(color, r + near * r / 2, Offset(r * 1.5f + i * (size.width - 3 * r) / 4, size.height / 2))
            }
        }
        Icon(Icons.phone, 28.dp, if (made) Palette.greenText else Palette.text)
    }
}

/** The typed fallback for a phone that can't scan. */
@Composable
fun ManualScreen(
    error: String?,
    checking: Boolean,
    onConnect: (link: String, key: String) -> Unit,
    onBack: () -> Unit,
) {
    var link by remember { mutableStateOf("") }
    // Not saved across process death: it's a secret.
    var key by remember { mutableStateOf("") }
    SetupPage(
        { LinkMark(if (checking) Link.Trying else Link.Open) },
        title = "Enter link and key",
        text = "Both come from the laptop. Run each command there and paste what it shows.",
        status = { if (error != null) StatusLine(error, Palette.redText) },
        buttons = {
            PrimaryButton(
                if (checking) "Connecting…" else "Connect", { onConnect(link, key) },
                enabled = !checking && link.isNotBlank() && key.isNotBlank(),
            )
            SecondaryButton("Scan the code instead", onBack)
        },
    ) {
        Field("Link", "usage-widget status", link, "Paste the link", KeyboardType.Uri, ImeAction.Next) { link = it }
        Spacer(Modifier.height(8.dp))
        Field(
            "Key", "usage-widget secret phone", key, "Paste the key",
            KeyboardType.Password, ImeAction.Done, PasswordVisualTransformation(),
        ) { key = it }
    }
}

/** Pairing worked. [onAddWidget] is null when the launcher can't pin widgets. */
@Composable
fun ConnectedScreen(
    snapshot: UsageSnapshot,
    onOpen: () -> Unit,
    onAddWidget: (() -> Unit)?,
    now: Instant = Clock.System.now(),
) {
    val accounts = orderAccounts(snapshot.accounts, OrderMode.MostUsable, emptySet(), now)
    SetupPage(
        { LinkMark(Link.Made) },
        title = "Connected",
        text = when (accounts.size) {
            0 -> "No accounts yet. Add one in cswap on the laptop and it appears here within 10 minutes."
            1 -> "Found 1 account in cswap. New ones show up on their own."
            else -> "Found ${accounts.size} accounts in cswap. New ones show up on their own."
        },
        buttons = {
            if (onAddWidget != null) {
                PrimaryButton("Add a widget", onAddWidget)
                SecondaryButton("Open the app", onOpen)
            } else {
                PrimaryButton("Open the app", onOpen)
            }
        },
    ) {
        if (accounts.isNotEmpty()) Group { accounts.forEach { AccountRow(it) } }
    }
}

@Composable
private fun AccountRow(a: Account) = ListRow(
    a.alias,
    { UsageMark(bindingPct(a)) },
    trailing = {
        when (a.cloudBackup) {
            CloudBackup.Ready -> Box(Modifier.semantics { contentDescription = "Cloud backup ready" }) {
                Icon(Icons.check, 16.dp, Palette.muted)
            }
            CloudBackup.None -> {}
            CloudBackup.TokenInvalid -> Label("Needs a new token", 13.sp, color = Palette.amberText, maxLines = 1)
        }
    },
) {
    val details = listOfNotNull(a.email, a.plan).joinToString(", ")
    if (details.isNotEmpty()) Label(details, 13.sp, color = Palette.muted, maxLines = 1)
}

/** The layout every setup screen shares, spacing included. Scrolls when the content is taller than the screen. */
@Composable
internal fun SetupPage(
    mark: @Composable () -> Unit,
    title: String,
    text: String,
    status: @Composable ColumnScope.() -> Unit = {},
    buttons: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(Palette.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
            .padding(start = 20.dp, top = 48.dp, end = 20.dp, bottom = 32.dp),
    ) {
        mark()
        Heading(title, Modifier.padding(top = 28.dp, bottom = 10.dp))
        Label(text, 15.sp, color = Palette.muted, lineHeight = 1.5.em)
        Spacer(Modifier.height(32.dp))
        content()
        // Two spacers: when the page scrolls, the weighted one shrinks to nothing.
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = status)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = buttons)
    }
}

private val FieldShape = RoundedCornerShape(14.dp)

/**
 * One filled box to tap and type in, outlined while typing. Its name sits above it on the page,
 * opposite the laptop [command] that shows the value.
 */
@Composable
private fun Field(
    name: String,
    command: String,
    value: String,
    hint: String,
    keyboard: KeyboardType,
    action: ImeAction,
    transformation: VisualTransformation = VisualTransformation.None,
    onChange: (String) -> Unit,
) = Column(Modifier.padding(vertical = 11.dp)) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Label(name, 15.sp, weight = FontWeight.Medium)
        Command(command, 11.5.sp, Palette.muted)
    }
    BasicTextField(
        value, onChange,
        Modifier.fillMaxWidth().semantics { contentDescription = name },
        textStyle = textStyle(16.sp),
        singleLine = true,
        cursorBrush = SolidColor(Palette.text),
        visualTransformation = transformation,
        interactionSource = interactions,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = keyboard, imeAction = action),
        decorationBox = { field ->
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 50.dp)
                    .background(Palette.card, FieldShape)
                    .border(1.dp, if (focused) Palette.muted else Palette.border, FieldShape)
                    .padding(horizontal = 16.dp),
                Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Label(hint, 16.sp, color = Palette.faint, maxLines = 1)
                field()
            }
        },
    )
}
