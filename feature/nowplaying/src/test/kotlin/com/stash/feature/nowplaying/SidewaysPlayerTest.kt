package com.stash.feature.nowplaying

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.stash.core.ui.layout.WindowShape
import com.stash.feature.nowplaying.ui.NpSpacing
import com.stash.feature.nowplaying.ui.tightened
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val UPRIGHT = "es-rES-w360dp-h800dp-port-xxhdpi"

/** Now Playing with the phone on its side: under its top bar some 256 dp are left, less than the controls and the art need. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rES-w800dp-h360dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SidewaysPlayerTest {

    @get:Rule
    val rule = createComposeRule()

    private fun boxOf(tag: String): Rect {
        val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
        return Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))
    }

    /** The art over or beside a stack [stackHeight] dp tall whose last piece is the controls, in a [width] x [height] room. */
    private fun showBody(shape: WindowShape, width: Int, height: Int, stackHeight: Int) {
        rule.setContent {
            Box(Modifier.size(width.dp, height.dp).testTag("room")) {
                NowPlayingBody(
                    modifier = Modifier.fillMaxSize(),
                    shape = shape,
                    art = { Box(Modifier.testTag("art")) },
                    stack = {
                        Box(Modifier.fillMaxWidth().height((stackHeight - 60).dp).testTag("title"))
                        Box(Modifier.fillMaxWidth().height(60.dp).testTag("controls"))
                    },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun assertInside(tag: String) {
        val room = boxOf("room")
        val box = boxOf(tag)
        assertTrue("$tag $box in $room", box.top >= room.top - 1 && box.bottom <= room.bottom + 1 && box.left >= room.left - 1 && box.right <= room.right + 1)
    }

    @Test fun `the art is beside the controls and nothing is cut`() {
        showBody(WindowShape.SIDEWAYS, width = 750, height = 256, stackHeight = 242)
        listOf("art", "title", "controls").forEach(::assertInside)
        val art = boxOf("art")
        assertEquals("square", art.width, art.height, 1f)
        assertTrue("a cover worth seeing: ${art.width}", art.width >= 200 * 3)
        assertTrue("side by side", art.right < boxOf("controls").left)
    }

    @Test fun `at a large font the controls are a scroll away`() {
        showBody(WindowShape.SIDEWAYS, width = 750, height = 256, stackHeight = 400)
        rule.onNodeWithTag("controls").performScrollTo().assertIsDisplayed()
        assertInside("controls")
        assertInside("art")
    }

    @Test fun `half a split screen scrolls too`() {
        showBody(WindowShape.SHORT, width = 360, height = 256, stackHeight = 290)
        rule.onNodeWithTag("controls").performScrollTo().assertIsDisplayed()
        assertInside("controls")
    }

    @Test @Config(qualifiers = UPRIGHT)
    fun `upright the art is over the controls`() {
        showBody(WindowShape.TALL, width = 312, height = 640, stackHeight = 290)
        listOf("art", "title", "controls").forEach(::assertInside)
        assertTrue(boxOf("art").bottom <= boxOf("title").top)
    }

    private fun showLyrics(shape: WindowShape, width: Int, height: Int) {
        rule.setContent {
            Box(Modifier.size(width.dp, height.dp).testTag("room")) {
                LyricsBody(
                    shape = shape,
                    header = { Box(Modifier.fillMaxWidth().height(64.dp).testTag("header")) },
                    pane = { modifier -> Box(modifier.testTag("lyrics")) },
                    foot = { Box(Modifier.fillMaxWidth().height(130.dp).testTag("foot")) },
                )
            }
        }
        rule.waitForIdle()
    }

    @Test fun `the lyrics have the whole height beside the controls`() {
        showLyrics(WindowShape.SIDEWAYS, width = 750, height = 256)
        listOf("header", "foot", "lyrics").forEach(::assertInside)
        assertEquals(boxOf("room").height, boxOf("lyrics").height, 1f)
        assertTrue(boxOf("foot").right <= boxOf("lyrics").left + 1)
    }

    @Test @Config(qualifiers = UPRIGHT)
    fun `upright the lyrics are between the header and the controls`() {
        showLyrics(WindowShape.TALL, width = 360, height = 640)
        assertEquals(boxOf("header").bottom, boxOf("lyrics").top, 1f)
        assertEquals(boxOf("lyrics").bottom, boxOf("foot").top, 1f)
        assertInside("foot")
    }

    @Test fun `on its side the pieces come closer, never further apart`() {
        val spacing = NpSpacing()
        val tight = spacing.tightened()
        assertTrue(tight.infoToProgress < spacing.infoToProgress)
        assertTrue(tight.controlsToUpNext <= spacing.controlsToUpNext)
        assertEquals("the words keep their size", spacing.titleSize, tight.titleSize)
        val closer = spacing.copy(infoToProgress = 1f, progressToControls = 1f)
        assertEquals(1f, closer.tightened().infoToProgress)
        assertEquals(1f, closer.tightened().progressToControls)
    }
}
