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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.owner.claudeusage.domain.Account
import dev.owner.claudeusage.domain.CloudBackup
import dev.owner.claudeusage.domain.OrderMode
import dev.owner.claudeusage.domain.UsageSnapshot
import dev.owner.claudeusage.domain.bindingPct
import dev.owner.claudeusage.domain.orderAccounts
import dev.owner.claudeusage.ui.components.Command
import dev.owner.claudeusage.ui.components.Detail
import dev.owner.claudeusage.ui.components.Group
import dev.owner.claudeusage.ui.components.ListRow
import dev.owner.claudeusage.ui.components.PrimaryButton
import dev.owner.claudeusage.ui.components.SecondaryButton
import dev.owner.claudeusage.ui.components.StatusLine
import dev.owner.claudeusage.ui.components.UsageMark
import dev.owner.claudeusage.ui.theme.Heading
import dev.owner.claudeusage.ui.theme.Icon
import dev.owner.claudeusage.ui.theme.Icons
import dev.owner.claudeusage.ui.theme.Label
import dev.owner.claudeusage.ui.theme.Palette
import dev.owner.claudeusage.ui.theme.textStyle
import kotlin.time.Clock
import kotlin.time.Instant

/** Board 1. [checking] shows while a scanned code is tried against the Worker. [onCancel] is there when the phone is already paired. */
@Composable
fun ConnectScreen(
    error: String?,
    checking: Boolean,
    onScan: () -> Unit,
    onManual: () -> Unit,
    onCancel: (() -> Unit)? = null,
) = SetupPage(
    Icons.spark, Palette.spark,
    title = "Connect to\nyour laptop",
    text = "Pair once. After that the app and widgets stay current, even when the laptop is off.",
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
    }
}

/** The camera view, in the one box on the page. */
@Composable
fun ScanScreen(onManual: () -> Unit, onBack: () -> Unit, viewfinder: @Composable () -> Unit) = SetupPage(
    Icons.scan, Palette.text,
    title = "Scan the code",
    text = "Run usage-widget pair on the laptop and point the phone at the code.",
    buttons = {
        SecondaryButton("Enter link and key instead", onManual)
        SecondaryButton("Back", onBack)
    },
) {
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Palette.card)) { viewfinder() }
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
        Icons.spark, Palette.spark,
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
        Icons.connected, Palette.greenText,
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
        if (accounts.any { it.cloudBackup == CloudBackup.None }) {
            Label(
                "\"No backup\" means this account can't be checked while the laptop is off. You can add it later in Settings.",
                13.sp, Modifier.padding(top = 16.dp), color = Palette.muted, lineHeight = 1.5.em,
            )
        }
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
            CloudBackup.None -> Label("No backup", 13.sp, color = Palette.amberText, maxLines = 1)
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
    icon: ImageVector,
    iconTint: Color,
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
        Icon(icon, 32.dp, iconTint)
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
        Command(command, 12.sp, Palette.muted)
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
