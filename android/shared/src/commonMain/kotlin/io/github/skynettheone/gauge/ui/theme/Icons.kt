package io.github.skynettheone.gauge.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Line icons as SVG paths, on a 24 px grid. Each is built when it is first drawn. */
object Icons {
    val spark by icon(
        "spark", 2.2f,
        "M12 2v20M2 12h20M4.9 4.9l14.2 14.2M19.1 4.9L4.9 19.1M7 3.3l10 17.4M17 3.3L7 20.7M3.3 7l17.4 10M20.7 7L3.3 17",
    )
    val terminal by icon("terminal", 1.75f, "m4 17 6-6-6-6", "M12 19h8")
    val scan by icon(
        "scan", 1.75f,
        "M3 7V5a2 2 0 0 1 2-2h2", "M17 3h2a2 2 0 0 1 2 2v2", "M21 17v2a2 2 0 0 1-2 2h-2",
        "M7 21H5a2 2 0 0 1-2-2v-2", "M7 12h10",
    )
    val shield by icon(
        "shield", 1.75f,
        "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 " +
            "6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
        "m9 12 2 2 4-4",
    )
    val connected by icon("connected", 1.75f, "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0z", "m9 12 2 2 4-4")
    val laptop by icon(
        "laptop", 1.75f,
        "M20 16V7a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v9m16 0H4m16 0 1.28 2.55a1 1 0 0 1-.9 1.45H3.62a1 1 0 0 1-.9-1.45L4 16",
    )
    val cloud by icon("cloud", 1.75f, "M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9z")
    val refresh by icon("refresh", 1.75f, "M21 12a9 9 0 1 1-9-9c2.52 0 4.93 1 6.74 2.74L21 8", "M21 3v5h-5")
    val check by icon("check", 2.2f, "M20 6 9 17l-5-5")

    val chevronRight by icon(
        "chevronRight", 1.75f,
        "m9 18 6-6-6-6",
    )
    val chevronLeft by icon(
        "chevronLeft", 1.75f,
        "m15 18-6-6 6-6",
    )
    val gauge by icon(
        "gauge", 1.75f,
        "m12 14 4-4",
        "M3.34 19a10 10 0 1 1 17.32 0",
    )
    val bell by icon(
        "bell", 1.75f,
        "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9",
        "M10.3 21a1.94 1.94 0 0 0 3.4 0",
    )
    val settings by icon(
        "settings", 1.75f,
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.7" +
            "3l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2" +
            ".73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a" +
            "2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 " +
            "0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.3" +
            "8a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
        "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z",
    )
    val warning by icon(
        "warning", 1.75f,
        "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3",
        "M12 9v4",
        "M12 17h.01",
    )
    val key by icon(
        "key", 1.75f,
        "M2.586 17.414A2 2 0 0 0 2 18.828V21a1 1 0 0 0 1 1h3a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h1a1 1 0 0 0 1" +
            "-1v-1a1 1 0 0 1 1-1h.172a2 2 0 0 0 1.414-.586l.814-.814a6.5 6.5 0 1 0-4-4z",
        "M16 7.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0z",
    )
    val clock by icon(
        "clock", 1.75f,
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0z",
        "M12 6v6l4 2",
    )
    val percent by icon(
        "percent", 1.75f,
        "M19 5 5 19",
        "M4 6.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z",
        "M15 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z",
    )
    val trend by icon(
        "trend", 1.75f,
        "M22 7 13.5 15.5 8.5 10.5 2 17",
        "M16 7h6v6",
    )
    val fresh by icon(
        "fresh", 1.75f,
        "M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1" +
            ".63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z",
    )
    val moon by icon(
        "moon", 1.75f,
        "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z",
    )
    val widget by icon(
        "widget", 1.75f,
        "M4.5 3h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-4a1.5 1.5 0 0 1" +
            " 1.5-1.5z",
        "M15.5 3h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-4a1.5 1.5 0 0 " +
            "1 1.5-1.5z",
        "M15.5 14h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-4a1.5 1.5 0 0" +
            " 1 1.5-1.5z",
        "M4.5 14h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-4a1.5 1.5 0 0 " +
            "1 1.5-1.5z",
    )
    val link by icon(
        "link", 1.75f,
        "M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71",
        "M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71",
    )
    val unlink by icon(
        "unlink", 1.75f,
        "m18.84 12.25 1.72-1.71a5 5 0 0 0-7.07-7.07l-1.72 1.71",
        "m5.17 11.75-1.71 1.71a5 5 0 0 0 7.07 7.07l1.71-1.71",
        "M8 2v3M2 8h3M16 22v-3M22 16h-3",
    )
    val offline by icon(
        "offline", 1.75f,
        "M12 20h.01",
        "M8.5 16.43a5 5 0 0 1 7 0",
        "M2 8.82a15 15 0 0 1 4.18-2.65",
        "M19 12.86a10 10 0 0 0-2.29-1.7",
        "M22 8.82a15 15 0 0 0-11.29-3.76",
        "M5 12.86a10 10 0 0 1 5.17-2.69",
        "m2 2 20 20",
    )
    val person by icon(
        "person", 1.75f,
        "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
        "M8 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z",
    )
    val people by icon(
        "people", 1.75f,
        "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2",
        "M5 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z",
        "M22 21v-2a4 4 0 0 0-3-3.87",
        "M16 3.13a4 4 0 0 1 0 7.75",
    )
    val info by icon("info", 1.75f, "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0z", "M12 16v-4", "M12 8h.01")
    val close by icon("close", 1.75f, "M18 6 6 18", "m6 6 12 12")
    val trash by icon(
        "trash", 1.75f,
        "M3 6h18", "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6", "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2", "M10 11v6", "M14 11v6",
    )
    val torch by icon(
        "torch", 1.75f,
        "M18 6c0 2-2 2-2 4v10a2 2 0 0 1-2 2h-4a2 2 0 0 1-2-2V10c0-2-2-2-2-4V2h12z", "M6 6h12", "M12 12h.01",
    )
    val keyboard by icon(
        "keyboard", 1.75f,
        "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z",
        "M6 8h.01M10 8h.01M14 8h.01M18 8h.01M8 12h.01M12 12h.01M16 12h.01M7 16h10",
    )
    val log by icon("log", 1.75f, "M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01")
    val battery by icon(
        "battery", 1.75f, "M4 7h12a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z", "M22 11v2", "M6 11v2",
    )
    val phone by icon(
        "phone", 1.75f, "M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z", "M12 18h.01",
    )
    val download by icon("download", 1.75f, "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10l5 5 5-5", "M12 15V3")
    val plus by icon("plus", 1.75f, "M5 12h14", "M12 5v14")
    val order by icon("order", 1.75f, "M21 16 17 20 13 16", "M17 20V4", "M3 8 7 4 11 8", "M7 4v16")
    val grip by icon(
        "grip", 1.75f,
        "M8 6a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
        "M8 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
        "M8 18a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
        "M14 6a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
        "M14 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
        "M14 18a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
    )

    private fun icon(name: String, stroke: Float, vararg paths: String) = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (p in paths) addPath(
                pathData = PathParser().parsePathString(p).toNodes(),
                stroke = SolidColor(Color.White),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }
}

/** Decorative: the text beside an icon always says the same thing. */
@Composable
fun Icon(icon: ImageVector, size: Dp, tint: Color, modifier: Modifier = Modifier) =
    Image(rememberVectorPainter(icon), null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
