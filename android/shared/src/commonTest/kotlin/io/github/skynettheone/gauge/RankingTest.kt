package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.NextChange
import io.github.skynettheone.gauge.domain.OrderMode
import io.github.skynettheone.gauge.domain.TileKey
import io.github.skynettheone.gauge.domain.bestAccount
import io.github.skynettheone.gauge.domain.bindingPct
import io.github.skynettheone.gauge.domain.freeAt
import io.github.skynettheone.gauge.domain.isUsable
import io.github.skynettheone.gauge.domain.nextToFree
import io.github.skynettheone.gauge.domain.orderAccounts
import io.github.skynettheone.gauge.domain.tileKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class RankingTest {
    private fun lim(pct: Int, reset: Duration? = null) = Limit(pct.toDouble(), reset?.let { NOW + it })

    private val personal = account("personal", lim(23, 3.hours), lim(21, 6.days), lim(6, 6.days))
    private val company =
        account("company", lim(0), Limit(72.0, NOW + 5.days, 18.0, NOW + 8.hours, willLastToReset = false))
    private val ultra = account("ultra", sevenDay = lim(97, 7.hours))
    private val blocked = account("delta", lim(0), lim(100, 65.hours), usableAt = NOW + 65.hours)

    @Test
    fun bindingIsTheHigherOf5hAnd7d() {
        assertEquals(23.0, bindingPct(personal))
        assertEquals(72.0, bindingPct(company))
        assertEquals(97.0, bindingPct(ultra))
        assertNull(bindingPct(account("x", fable = lim(50))))
    }

    @Test
    fun usableNeedsNoFullLimitAndNoFutureUsableAt() {
        assertTrue(isUsable(personal, NOW))
        assertFalse(isUsable(blocked, NOW))
        assertFalse(isUsable(account("x", lim(5), usableAt = NOW + 1.hours), NOW))
        assertTrue(isUsable(account("x", lim(5), usableAt = NOW - 1.hours), NOW))
        assertTrue(isUsable(account("x", lim(5), fable = lim(100)), NOW)) // Fable never blocks
    }

    @Test
    fun bestIsTheLowestBindingAndTiesGoToTheSooner7dReset() {
        assertEquals("personal", bestAccount(listOf(blocked, ultra, company, personal), NOW)?.alias)
        val later = account("later", lim(30), lim(10, 5.days))
        val sooner = account("sooner", lim(30), lim(10, 1.days))
        assertEquals("sooner", bestAccount(listOf(later, sooner), NOW)?.alias)
        assertNull(bestAccount(listOf(blocked, account("nodata")), NOW))
    }

    @Test
    fun nextToFreeWaitsForEveryFullLimit() {
        val both = account("both", lim(100, 2.hours), lim(100, 90.hours))
        val five = account("five", lim(100, 70.hours), lim(40, 5.days))
        val next = nextToFree(listOf(both, five, blocked), NOW)
        assertEquals("delta", next?.first?.alias)
        assertEquals(NOW + 65.hours, next?.second)
        assertEquals(NOW + 90.hours, freeAt(both, NOW))
        assertNull(nextToFree(listOf(personal), NOW))
    }

    @Test
    fun tilesShowWhatIsLeftAndTheNextChange() {
        assertEquals(TileKey(LimitKind.FiveHour, 77.0, NextChange.Resets(NOW + 3.hours)), tileKey(personal, NOW))
        assertEquals(TileKey(LimitKind.SevenDay, 28.0, NextChange.RunsOut(NOW + 8.hours)), tileKey(company, NOW))
        assertEquals(TileKey(LimitKind.SevenDay, 3.0, NextChange.Resets(NOW + 7.hours)), tileKey(ultra, NOW))
        assertEquals(TileKey(LimitKind.SevenDay, 0.0, NextChange.UsableAgain(NOW + 65.hours)), tileKey(blocked, NOW))
        assertNull(tileKey(account("nodata"), NOW))
    }

    @Test
    fun ordering() {
        val all = listOf(blocked, account("nodata"), ultra, company, personal)
        assertEquals(
            listOf("personal", "company", "ultra", "nodata", "delta"),
            orderAccounts(all, OrderMode.MostUsable, emptySet(), NOW).map { it.alias },
        )
        // An account missing from the saved order still shows, after the rest.
        val custom = OrderMode.Custom(listOf("ultra", "gone", "delta"))
        assertEquals(
            listOf("ultra", "delta", "personal", "nodata"),
            orderAccounts(all, custom, setOf("company"), NOW).map { it.alias },
        )
    }
}
