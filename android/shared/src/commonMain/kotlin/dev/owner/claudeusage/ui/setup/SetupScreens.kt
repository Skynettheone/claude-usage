package dev.owner.claudeusage.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import dev.owner.claudeusage.ui.components.Chip
import dev.owner.claudeusage.ui.components.Dot
import dev.owner.claudeusage.ui.components.Group
import dev.owner.claudeusage.ui.components.IconTile
import dev.owner.claudeusage.ui.components.ListRow
import dev.owner.claudeusage.ui.components.PrimaryButton
import dev.owner.claudeusage.ui.components.SecondaryButton
import dev.owner.claudeusage.ui.components.TextButton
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
    bottomGap = 14.dp,
    bottom = {
        if (error != null) ErrorText(error)
        Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(Icons.shield, 18.dp, Palette.greenText)
            Label("Your Claude logins never leave the laptop.", 13.sp, color = Palette.greenNote)
        }
        PrimaryButton(if (checking) "Connecting…" else "Scan code", onScan, Icons.scan, enabled = !checking)
        TextButton("Enter link and key instead", onManual)
    },
) {
    Group(Modifier.padding(top = 32.dp)) {
        ListRow(first = true) {
            IconTile(Icons.terminal)
            Column(Modifier.weight(1f).padding(vertical = 2.dp)) {
                Label("On the laptop, run", 15.sp, weight = FontWeight.SemiBold)
                Code("usage-widget pair", Modifier.padding(top = 8.dp))
            }
        }
        ListRow(first = false) {
            IconTile(Icons.scan)
            Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                Label("Scan the code it shows", 15.sp, weight = FontWeight.SemiBold)
                Label("It carries your private link and key", 12.sp, Modifier.padding(top = 2.dp), color = Palette.muted)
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
        text = "On the laptop, usage-widget status shows the link, and usage-widget secret phone shows the key.",
        bottomGap = 14.dp,
        bottom = {
            if (error != null) ErrorText(error)
            PrimaryButton("Connect", { onConnect(link, key) }, enabled = link.isNotBlank() && key.isNotBlank())
            TextButton("Scan the code instead", onBack)
        },
    ) {
        Column(Modifier.padding(top = 32.dp), Arrangement.spacedBy(16.dp)) {
            Field("Link", link, "https://…workers.dev", KeyboardType.Uri) { link = it }
            Field("Key", key, "", KeyboardType.Password, PasswordVisualTransformation()) { key = it }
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
        bottomGap = 12.dp,
        bottom = {
            if (onAddWidget != null) {
                PrimaryButton("Add a widget", onAddWidget)
                SecondaryButton("Open the app", onOpen)
            } else {
                PrimaryButton("Open the app", onOpen)
            }
        },
    ) {
        if (accounts.isNotEmpty()) {
            Group(Modifier.padding(top = 28.dp)) {
                accounts.forEachIndexed { i, a -> AccountRow(a, first = i == 0) }
            }
        }
        if (accounts.any { it.cloudBackup == CloudBackup.None }) {
            Label(
                "\"No backup\" means this account can't be checked while the laptop is off. You can add it later in Settings.",
                12.sp, Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp), color = Palette.muted, lineHeight = 1.5.em,
            )
        }
    }
}

@Composable
private fun AccountRow(a: Account, first: Boolean) = ListRow(first) {
    Dot(bindingPct(a)?.let { Palette.bar(level(it)) } ?: Palette.muted, Modifier.padding(horizontal = 4.dp).size(8.dp))
    Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
        Label(a.alias, 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
        val details = listOfNotNull(a.email, a.plan).joinToString(" · ")
        if (details.isNotEmpty()) Label(details, 12.sp, Modifier.padding(top = 2.dp), color = Palette.muted, maxLines = 1)
    }
    when (a.cloudBackup) {
        CloudBackup.Ready -> Box(Modifier.semantics { contentDescription = "Cloud backup ready" }) {
            Icon(Icons.check, 18.dp, Palette.greenText)
        }
        CloudBackup.None -> Chip("no backup", Palette.amberText, Palette.amberTile)
        CloudBackup.TokenInvalid -> Chip("needs a new token", Palette.amberText, Palette.amberTile)
    }
}

/** The layout both boards share. Scrolls when the content is taller than the screen. */
@Composable
private fun SetupPage(
    icon: ImageVector,
    iconSize: Dp,
    iconTint: Color,
    tile: Color,
    tileBorder: Color,
    title: String,
    text: String,
    bottomGap: Dp,
    bottom: @Composable ColumnScope.() -> Unit,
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
        content()
        // Two spacers: when the page scrolls, the weighted one shrinks to nothing.
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(bottomGap), content = bottom)
    }
}

@Composable
private fun ErrorText(text: String) =
    Label(text, 13.sp, Modifier.padding(horizontal = 4.dp), color = Palette.redText, lineHeight = 1.5.em)

@Composable
private fun Code(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.fillMaxWidth().background(Palette.background, shape).border(1.dp, Palette.border, shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        androidx.compose.foundation.text.BasicText(text, style = textStyle(13.sp).copy(fontFamily = FontFamily.Monospace))
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    hint: String,
    keyboard: KeyboardType,
    transformation: VisualTransformation = VisualTransformation.None,
    onChange: (String) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Label(label, 13.sp, Modifier.padding(horizontal = 4.dp), color = Palette.muted)
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value, onChange,
        Modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = textStyle(15.sp),
        singleLine = true,
        cursorBrush = SolidColor(Palette.text),
        visualTransformation = transformation,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = keyboard),
        decorationBox = { field ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).background(Palette.card, shape)
                    .border(1.dp, Palette.border, shape).padding(horizontal = 16.dp),
                Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Label(hint, 15.sp, color = Palette.muted)
                field()
            }
        },
    )
}
