package com.c1131g.reminder

import android.animation.ValueAnimator
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MotionAndroidTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun swappedPickLeavesOnlyTheNewOne() {
        var pick by mutableStateOf("First film")
        compose.setContent { CremTheme { SwapUp(pick, key = { it }) { Text(it) } } }
        compose.mainClock.autoAdvance = false
        pick = "Second film"
        compose.mainClock.advanceTimeBy(80)
        // With animations turned off, the old title leaves at once.
        if (ValueAnimator.areAnimatorsEnabled()) compose.onNodeWithText("First film").assertExists()
        // Picking again mid-swap still settles on the latest title.
        pick = "Third film"
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Third film").assertIsDisplayed()
        compose.onNodeWithText("First film").assertDoesNotExist()
        compose.onNodeWithText("Second film").assertDoesNotExist()
    }

    @Test
    fun completedReminderLeavesAndTheNextOneStaysOpen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val owner = UUID.randomUUID().toString()
        val due = LocalDateTime.now().minusDays(1)
        fun reminder(title: String, minutes: Long) = ReminderItem(
            UUID.randomUUID().toString(), owner, title, ReminderKind.CUSTOM, "", emptyList(),
            due.toLocalDate(), due.toLocalTime().withHour(9).plusMinutes(minutes), RepeatRule.ONCE,
        )
        runBlocking {
            ReminderData.showOwner(context, owner)
            ReminderData.upsert(context, reminder("Pay rent", 0))
            ReminderData.upsert(context, reminder("Water plants", 1))
        }
        try {
            compose.setContent { CremTheme { ReminderHome(owner, null, false, null, 0, null, {}, {}, {}) } }
            compose.onNodeWithContentDescription("Complete Pay rent").performClick()
            compose.onNodeWithContentDescription("Undo completing Pay rent").assertIsDisplayed()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithContentDescription("Undo completing Pay rent").fetchSemanticsNodes().isEmpty()
            }
            compose.onNodeWithContentDescription("Complete Water plants").assertIsDisplayed()
        } finally {
            runBlocking { ReminderData.showOwner(context, null) }
        }
    }
}
