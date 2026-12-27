package com.stash.core.ui.util

import androidx.compose.ui.test.junit4.createComposeRule
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How long an album or a playlist lasts, in the phone's language. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DurationFormatTest {
    @get:Rule
    val rule = createComposeRule()

    private fun totals(vararg minutes: Int): List<String> {
        var read = emptyList<String>()
        rule.setContent { read = minutes.map { formatTotalDuration(it * 60_000L) } }
        rule.waitForIdle()
        return read
    }

    @Test fun `hours and minutes, and neither when there are none`() {
        assertThat(totals(83, 120, 42, 0)).containsExactly("1 hr 23 min", "2 hr", "42 min", "0 min").inOrder()
    }

    @Test @Config(qualifiers = "es-rES") fun `in Spanish an hour is h`() {
        assertThat(totals(83, 120, 42)).containsExactly("1 h 23 min", "2 h", "42 min").inOrder()
    }
}
