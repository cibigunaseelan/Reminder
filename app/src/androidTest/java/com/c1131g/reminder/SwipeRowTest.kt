package com.c1131g.reminder

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SwipeRowTest {
    @get:Rule val compose = createComposeRule()
    private var done = 0
    private var other = 0

    private fun show(withLeft: Boolean = true) =
        compose.setContent {
            CremTheme {
                val right = SwipeAction("Done", Icons.Rounded.Check, Color.Green) { done++ }
                val left = SwipeAction("Other", Icons.Rounded.Check, Color.Red) { other++ }
                SwipeRow(Color.White, right, left.takeIf { withLeft }) { Text("Row", Modifier.fillMaxWidth().height(56.dp)) }
            }
        }

    private fun pull(by: Int) {
        compose.onNodeWithText("Row").performTouchInput { swipe(center, center.copy(x = center.x + by.dp.toPx()), 300) }
        compose.waitForIdle()
    }

    @Test fun aShortPullDoesNothing() {
        show()
        pull(40)
        assertEquals(0 to 0, done to other)
    }

    @Test fun aLongPullActsOnceOnItsSide() {
        show()
        pull(150)
        assertEquals(1 to 0, done to other)
        pull(-150)
        assertEquals(1 to 1, done to other)
    }

    @Test fun aSideWithoutAnActionStaysPut() {
        show(withLeft = false)
        pull(-150)
        assertEquals(0 to 0, done to other)
    }
}
