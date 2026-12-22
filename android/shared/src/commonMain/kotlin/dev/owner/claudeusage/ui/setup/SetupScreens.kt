package dev.owner.claudeusage.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.domain.Account
import dev.owner.claudeusage.domain.CloudBackup
import dev.owner.claudeusage.domain.OrderMode
import dev.owner.claudeusage.domain.UsageSnapshot
import dev.owner.claudeusage.domain.bindingPct
import dev.owner.claudeusage.domain.level
import dev.owner.claudeusage.domain.orderAccounts
import dev.owner.claudeusage.ui.components.CardInset
import dev.owner.claudeusage.ui.components.Chip
import dev.owner.claudeusage.ui.components.Dot
import dev.owner.claudeusage.ui.components.Group
import dev.owner.claudeusage.ui.components.IconTile
import dev.owner.claudeusage.ui.components.ListRow
import dev.owner.claudeusage.ui.components.PrimaryButton
import dev.owner.claudeusage.ui.components.SecondaryButton
import dev.owner.claudeusage.ui.components.StatusLine
import dev.owner.claudeusage.ui.theme.Heading
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.theme.textStyle
import kotlin.time.Clock
import kotlin.time.Instant

/** Board 1. [checking] shows while a scanned code is tried against the Worker. */
@Composable
fun ConnectScreen(error: String?, checking: Boolean, onScan: () -> Unit, onManual: () -> Unit) = SetupPage(
    Icons.spark, 38.dp, Palette.spark, Palette.card, Palette.border,
    title = "Connect to\nyour laptop",
    text = "Pair once. After that the app and widgets stay current, even when the laptop is off.",
    status = {
        if (error != null) StatusLine(error, Palette.redText)
        StatusLine("Your Claude logins never leave the laptop.", Palette.greenNote, Icons.shield, Palette.greenText)
    },
    buttons = {
        PrimaryButton(if (checking) "Connecting…" else "Scan code", onScan, Icons.scan, enabled = !checking)
        SecondaryButton("Enter link and key instead", onManual)
    },
) {
    Group {
        ListRow(first = true) {
            IconTile(Icons.terminal)
            Column(Modifier.weight(1f)) {
                Label("On the laptop, run", 15.sp, weight = FontWeight.SemiBold)
                Code("usage-widget pair", Modifier.padding(top = 8.dp))
            }
        }
        ListRow(first = false) {
            IconTile(Icons.scan)
            Column(Modifier.weight(1f)) {
                Label("Scan the code it shows", 15.sp, weight = FontWeight.SemiBold)
                Label("It carries your private link and key", 12.sp, Modifier.padding(top = 4.dp), color = Palette.muted)
            }
        }
    }
}

/** The typed fallback for a phone that can't scan. */
@Composable
fun ManualScreen(error: String?, onConnect: (link: String, key: String) -> Unit, onBack: () -> Unit) {
    var link by remember { mutableStateOf("") }
    // Not saved across process death: it's a secret.
    var key by remember { mutableStateOf("") }
    SetupPage(
        Icons.spark, 38.dp, Palette.spark, Palette.card, Palette.border,
        title = "Enter link\nand key",
        text = "Both are on your laptop. Run each command there, then paste what it shows here.",
        status = { if (error != null) StatusLine(error, Palette.redText) },
        buttons = {
            PrimaryButton("Connect", { onConnect(link, key) }, enabled = link.isNotBlank() && key.isNotBlank())
            SecondaryButton("Scan the code instead", onBack)
        },
    ) {
        Group {
            FieldRow(true, "Link", "usage-widget status", link, "Paste the link", KeyboardType.Uri, ImeAction.Next) {
                link = it
            }
            FieldRow(
                false, "Key", "usage-widget secret phone", key, "Paste the key",
                KeyboardType.Password, ImeAction.Done, PasswordVisualTransformation(),
            ) { key = it }
        }
    }
}

/** Board 2. [onAddWidget] is null when the launcher can't pin widgets. */
@Composable
fun ConnectedScreen(
    snapshot: UsageSnapshot,
    onOpen: () -> Unit,
    onAddWidget: (() -> Unit)?,
    now: Instant = Clock.System.now(),
) {
    val accounts = orderAccounts(snapshot.accounts, OrderMode.MostUsable, emptySet(), now)
    SetupPage(
        Icons.connected, 36.dp, Palette.greenText, Palette.greenTile, Color.Transparent,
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
        if (accounts.isNotEmpty()) {
            Group {
                accounts.forEachIndexed { i, a -> AccountRow(a, first = i == 0) }
            }
        }
        if (accounts.any { it.cloudBackup == CloudBackup.None }) {
            Label(
                "\"No backup\" means this account can't be checked while the laptop is off. You can add it later in Settings.",
                12.sp, Modifier.padding(start = CardInset, end = CardInset, top = 12.dp), color = Palette.muted, lineHeight = 1.5.em,
            )
        }
    }
}

@Composable
private fun AccountRow(a: Account, first: Boolean) = ListRow(first) {
    Dot(bindingPct(a)?.let { Palette.bar(level(it)) } ?: Palette.muted, Modifier.padding(horizontal = 4.dp).size(8.dp))
    Column(Modifier.weight(1f)) {
        Label(a.alias, 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
        val details = listOfNotNull(a.email, a.plan).joinToString(" · ")
        if (details.isNotEmpty()) Label(details, 12.sp, Modifier.padding(top = 4.dp), color = Palette.muted, maxLines = 1)
    }
    when (a.cloudBackup) {
        CloudBackup.Ready -> Box(Modifier.semantics { contentDescription = "Cloud backup ready" }) {
            Icon(Icons.check, 18.dp, Palette.greenText)
        }
        CloudBackup.None -> Chip("no backup", Palette.amberText, Palette.amberTile)
        CloudBackup.TokenInvalid -> Chip("needs a new token", Palette.amberText, Palette.amberTile)
    }
}

/** The layout every setup screen shares, spacing included. Scrolls when the content is taller than the screen. */
@Composable
private fun SetupPage(
    icon: ImageVector,
    iconSize: Dp,
    iconTint: Color,
    tile: Color,
    tileBorder: Color,
    title: String,
    text: String,
    status: @Composable ColumnScope.() -> Unit = {},
    buttons: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(Palette.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
            .padding(start = 24.dp, top = 40.dp, end = 24.dp, bottom = 32.dp),
    ) {
        val shape = RoundedCornerShape(24.dp)
        Box(Modifier.size(72.dp).background(tile, shape).border(1.dp, tileBorder, shape), Alignment.Center) {
            Icon(icon, iconSize, iconTint)
        }
        Heading(title, Modifier.padding(top = 32.dp, bottom = 12.dp))
        Label(text, 15.sp, color = Palette.muted, lineHeight = 1.5.em)
        Spacer(Modifier.height(32.dp))
        content()
        // Two spacers: when the page scrolls, the weighted one shrinks to nothing.
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = status)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = buttons)
    }
}

@Composable
private fun Code(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().background(Palette.background, CircleShape).border(1.dp, Palette.border, CircleShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        BasicText(text, style = textStyle(13.sp).copy(fontFamily = FontFamily.Monospace))
    }
}

/** A card row with the field's name, the laptop [command] that shows its value, and the box to paste it in. */
@Composable
private fun FieldRow(
    first: Boolean,
    name: String,
    command: String,
    value: String,
    hint: String,
    keyboard: KeyboardType,
    action: ImeAction,
    transformation: VisualTransformation = VisualTransformation.None,
    onChange: (String) -> Unit,
) = ListRow(first) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    Column(Modifier.weight(1f)) {
        Label(name, 15.sp, weight = FontWeight.SemiBold)
        BasicText(
            buildAnnotatedString {
                append("Shown by ")
                withStyle(SpanStyle(Palette.text, fontFamily = FontFamily.Monospace)) { append(command) }
            },
            Modifier.padding(top = 4.dp, bottom = 10.dp),
            textStyle(12.sp, color = Palette.muted),
        )
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().semantics { contentDescription = name },
            textStyle = textStyle(15.sp),
            singleLine = true,
            cursorBrush = SolidColor(Palette.text),
            visualTransformation = transformation,
            interactionSource = interactions,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = keyboard, imeAction = action),
            decorationBox = { field ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Palette.background, CircleShape)
                        .border(1.dp, if (focused) Palette.soft else Palette.border, CircleShape)
                        .padding(horizontal = 16.dp),
                    Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) Label(hint, 15.sp, color = Palette.muted, maxLines = 1)
                    field()
                }
            },
        )
    }
}
