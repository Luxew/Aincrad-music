package com.stash.feature.nowplaying

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** The mini player's height: the web's 60 dp until the phone's font makes its two lines taller than that. */
class MiniHeightTest {

    @Test fun `60 dp at the normal font, and while its two lines still fit`() {
        assertEquals(60.dp, miniHeight(titleLine = 18.dp, artistLine = 16.dp))
        assertEquals(60.dp, miniHeight(titleLine = 23.dp, artistLine = 21.dp))
    }

    @Test fun `past that it holds both lines and the space around them`() {
        assertEquals(84.dp, miniHeight(titleLine = 36.dp, artistLine = 32.dp))
    }
}
