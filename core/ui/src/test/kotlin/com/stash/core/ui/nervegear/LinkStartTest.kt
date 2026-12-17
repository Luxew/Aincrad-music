package com.stash.core.ui.nervegear

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Link Start never holds the app (docs/DESIGN.md): it ends by itself, once; Skip and a tap anywhere end it at once;
 * and Skip is a real 48 dp button TalkBack can name. The clock is driven by hand.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LinkStartTest {
    @get:Rule val rule = createComposeRule()

    private var finished = 0

    @Before fun driveTheClockByHand() {
        rule.mainClock.autoAdvance = false
    }

    private fun show(mode: LinkStartMode) {
        rule.setContent { MaterialTheme { LinkStart(onFinished = { finished++ }, mode = mode) } }
    }

    @Test fun `it ends by itself once the sequence is over, and only once`() {
        show(LinkStartMode.STANDARD)
        rule.mainClock.advanceTimeBy(1_000L)
        assertThat(finished).isEqualTo(0)
        rule.mainClock.advanceTimeBy(LinkStartTimeline.totalMs(LinkStartMode.STANDARD))
        assertThat(finished).isEqualTo(1)
        rule.mainClock.advanceTimeBy(2_000L)
        assertThat(finished).isEqualTo(1)
    }

    @Test fun `the reduced fade is over within a second`() {
        show(LinkStartMode.REDUCED)
        rule.mainClock.advanceTimeBy(1_000L)
        assertThat(finished).isEqualTo(1)
    }

    @Test fun `Skip ends it at once, and the sequence running out later does not end it again`() {
        show(LinkStartMode.STANDARD)
        rule.mainClock.advanceTimeBy(300L)
        rule.onNodeWithText("Skip").assertHasClickAction().performClick()
        assertThat(finished).isEqualTo(1)
        rule.mainClock.advanceTimeBy(5_000L)
        assertThat(finished).isEqualTo(1)
    }

    @Test fun `a tap anywhere ends it too`() {
        show(LinkStartMode.STANDARD)
        rule.mainClock.advanceTimeBy(300L)
        rule.onRoot().performTouchInput { click(center) }
        assertThat(finished).isEqualTo(1)
    }

    @Test fun `Skip is a 48 dp target, and TalkBack can tell what is on screen`() {
        show(LinkStartMode.REDUCED)
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("Skip").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        rule.onNodeWithContentDescription("Link Start intro").assertExists()
    }
}
