package com.stash.feature.nowplaying.ui

import android.content.res.Resources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A big queue's window in Up next: the last row says how many songs follow it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QueueMoreSongsTest {

    private val res: Resources get() = RuntimeEnvironment.getApplication().resources

    @Test fun `the row counts the songs after the window`() {
        assertEquals("And 72,093 more songs", moreSongsLabel(res, 72_093))
        assertEquals("And 1 more song", moreSongsLabel(res, 1))
    }

    @Test @Config(qualifiers = "es-rES") fun `the row in Spanish, with its own thousands separator`() {
        assertEquals("Y 72.093 canciones más", moreSongsLabel(res, 72_093))
        assertEquals("Y 1 canción más", moreSongsLabel(res, 1))
    }

    @Test fun `Next stays on at the window's last song while more follow`() {
        // 500 in the window, the last one playing, 72,000 after it.
        assertTrue(hasNextInQueue(queueSize = 0 + 500 + 72_000, currentIndex = 0 + 499, repeatAll = false))
        assertFalse(hasNextInQueue(queueSize = 0 + 500 + 0, currentIndex = 0 + 499, repeatAll = false))
        // Previous at the window's first song, with songs before it.
        assertTrue(hasPreviousInQueue(queueSize = 1_000 + 500 + 0, currentIndex = 1_000 + 0, repeatAll = false))
    }
}
