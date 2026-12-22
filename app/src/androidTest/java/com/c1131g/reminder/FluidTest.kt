package com.c1131g.reminder

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The gestures that commit something: they must not fire early, and must fire once. */
@RunWith(AndroidJUnit4::class)
class FluidTest {
    @get:Rule val compose = createComposeRule()
    private var done by mutableIntStateOf(0)

    private fun showHold() = compose.setContent { CremTheme { HoldToDelete({ done++ }) } }

    @Test fun aTapDoesNotDelete() {
        showHold()
        compose.onNodeWithText("Hold to delete").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(0, done)
    }

    @Test fun holdingDeletesOnce() {
        showHold()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Hold to delete").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        assertEquals(0, done)
        compose.mainClock.advanceTimeBy(400)
        assertEquals(1, done)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Hold to delete").performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(1, done)
    }

    @Test fun aScreenReaderDeletesInOneStep() {
        showHold()
        compose.onNodeWithText("Hold to delete").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(1, done) }
    }

    @Test fun aClosedSheetLeavesAndOpensFresh() {
        var open by mutableStateOf(true)
        compose.setContent { CremTheme { WhileOpen(open) { AppSheet({ open = false }) { Text("Inside") } } } }
        compose.onNodeWithText("Inside").assertIsDisplayed()
        open = false
        compose.waitForIdle()
        compose.onNodeWithText("Inside").assertDoesNotExist()
        open = true
        compose.waitForIdle()
        compose.onNodeWithText("Inside").assertIsDisplayed()
    }
}
