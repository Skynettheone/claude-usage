package io.github.skynettheone.gauge.ui.theme

import androidx.compose.ui.graphics.Color

/** The widget's surfaces, shared with its preview in the app. */
object WidgetLook {
    fun card(opacity: Int) = Color(0xFF18181A).copy(alpha = opacity / 100f)

    /** The best account's own surface never fades away completely, so its green words stay readable. */
    fun best(opacity: Int) = Color(0xFF12261A).copy(alpha = opacity.coerceAtLeast(45) / 100f)

    // Light laid over the card, so they fit any opacity.
    val tile = Color(0x0AFFFFFF)
    val track = Color(0x16FFFFFF)
    val quiet = Color(0xFF9A9A9F)
}
