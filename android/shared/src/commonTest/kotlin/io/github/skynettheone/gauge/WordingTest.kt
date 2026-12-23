package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.ui.typed
import kotlin.test.Test
import kotlin.test.assertEquals

class WordingTest {
    @Test
    fun namesAreQuotedOnlyWhenPowerShellWouldMisreadThem() {
        val names = listOf("alpha", "bravo@example.com", "work #2", "Pat's", "\$home")
        assertEquals(listOf("alpha", "bravo@example.com", "'work #2'", "'Pat''s'", "'\$home'"), names.map(::typed))
    }
}
