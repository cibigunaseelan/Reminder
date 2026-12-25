package com.c1131g.reminder

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpinReelTest {
    @Test fun theReelStopsOnThePickAndNeverRepeatsATitleTwiceInARow() {
        repeat(50) { seed ->
            val reel = reelTitles(listOf("Dune", "Heat", "Alien", "Up"), "Heat", Random(seed))
            assertEquals(26, reel.size)
            assertEquals("Heat", reel.last())
            assertEquals(1, reel.count { it == "Heat" })
            assertTrue(reel.zipWithNext().none { (a, b) -> a == b })
        }
    }

    @Test fun aShortListStillWorks() {
        assertEquals(listOf("Heat"), reelTitles(listOf("Heat"), "Heat", Random(1)))
        assertEquals("Heat", reelTitles(listOf("Heat", "Up"), "Heat", Random(1)).last())
    }
}
