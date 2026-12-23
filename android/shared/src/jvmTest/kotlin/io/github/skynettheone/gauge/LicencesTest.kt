package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.res.Res
import io.github.skynettheone.gauge.ui.about.Licence
import io.github.skynettheone.gauge.ui.about.paragraphs
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LicencesTest {
    @Test
    fun `every licence is in the app and names who holds the copyright`() = runTest {
        for (licence in Licence.entries) {
            val text = paragraphs(Res.readBytes("files/licences/${licence.file}.txt").decodeToString())
            assertTrue(text.any { "Copyright" in it }, licence.title)
        }
    }

    @Test
    fun `wrapped lines are joined, and headings and drawn lines stand apart`() {
        val text = "Copyright 2020 Someone\n\n-----------------\nSOME LICENSE Version 1.1\n-----------------\n\nPREAMBLE\nThe goals\nare simple.\n"
        assertEquals(listOf("Copyright 2020 Someone", "SOME LICENSE Version 1.1", "PREAMBLE", "The goals are simple."), paragraphs(text))
    }
}
