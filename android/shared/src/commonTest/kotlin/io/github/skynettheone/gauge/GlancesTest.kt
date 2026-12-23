package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.data.WidgetLayout
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.Glance
import io.github.skynettheone.gauge.domain.Level
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.WidgetShape
import io.github.skynettheone.gauge.domain.glance
import io.github.skynettheone.gauge.domain.widgetShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.datetime.TimeZone

class GlancesTest {
    private fun Account.shown(used: Boolean = false) = glance(this, used, NOW, TimeZone.UTC)

    @Test
    fun `an account shows what is left and when it resets`() {
        val a = account("alpha", Limit(23.0, NOW + 3.hours), Limit(21.0, NOW + 5.days))
        assertEquals(Glance("alpha", "77%", "left", "5h, resets 13:00", "13:00", 23.0, Level.Green), a.shown())
        assertEquals("23%" to "used", a.shown(true).let { it.number to it.unit })
    }

    @Test
    fun `running out early says when`() {
        val a = account("bravo", Limit(0.0), Limit(72.0, NOW + 5.days, 18.0, NOW + 3.hours, false))
        assertEquals(Glance("bravo", "28%", "left", "7d, out ~13:00", "out 13:00", 72.0, Level.Amber, runsOut = true), a.shown())
    }

    @Test
    fun `a full account counts down to when it can be used`() {
        val a = account("delta", Limit(0.0), Limit(100.0, NOW + 2.days + 17.hours))
        assertEquals(Glance("delta", "2d 17h", "", "until usable", "Dec 24", 100.0, Level.Red, blocked = true), a.shown())
        assertEquals("Back" to "probably reset", glance(a, false, NOW + 3.days, TimeZone.UTC).let { it.number to it.change })
    }

    @Test
    fun `a widget shows more as it gets bigger`() {
        fun shape(wide: Int, room: Int, layout: WidgetLayout = WidgetLayout.Fits) = widgetShape(wide.toFloat(), room.toFloat(), 560f, layout)
        assertEquals(WidgetShape.Lines, shape(336, 60))
        assertEquals(WidgetShape.Lines, shape(336, 90))
        assertEquals(WidgetShape.Narrow, shape(140, 140))
        assertEquals(WidgetShape.Narrow, shape(140, 620))
        assertEquals(WidgetShape.Lines, shape(214, 120))
        assertEquals(WidgetShape.Narrow, shape(214, 180))
        assertEquals(WidgetShape.Every, shape(214, 580))
        // The list of every limit would be cut through.
        assertEquals(WidgetShape.Narrow, shape(214, 480))
        assertEquals(WidgetShape.Tiles, shape(336, 480))
        assertEquals(WidgetShape.Compact, shape(336, 140))
        assertEquals(WidgetShape.Tiles, shape(336, 240))
        assertEquals(WidgetShape.Every, shape(336, 620))
        // A chosen layout holds wherever there is space for it.
        assertEquals(WidgetShape.Tiles, shape(336, 620, WidgetLayout.Tiles))
        assertEquals(WidgetShape.Every, shape(336, 140, WidgetLayout.Every))
        assertEquals(WidgetShape.Lines, shape(336, 60, WidgetLayout.Every))
    }

    @Test
    fun `no numbers yet`() = assertEquals("Not known", account("echo").shown().change)
}
