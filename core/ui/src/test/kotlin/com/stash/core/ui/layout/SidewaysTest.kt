package com.stash.core.ui.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SIDEWAYS = "es-rES-w800dp-h360dp-land-xxhdpi"
private const val UPRIGHT = "es-rES-w360dp-h800dp-port-xxhdpi"

/** The shared pieces of a page with the phone on its side, and that upright they are as they were. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SidewaysTest {

    @get:Rule
    val rule = createComposeRule()

    /** Where [tag] is laid out, whether or not something above it clips it. */
    private fun boxOf(tag: String): Rect {
        val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
        return Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))
    }

    private fun showHeader() = rule.setContent {
        CoverHeader(Modifier.testTag("header")) {
            Box(Modifier.testTag("cover"))
            Box(Modifier.height(200.dp).testTag("words"))
        }
    }

    @Test @Config(qualifiers = SIDEWAYS)
    fun `a page's cover and its words are side by side, both on the screen`() {
        showHeader()
        val (header, cover, words) = listOf("header", "cover", "words").map(::boxOf)
        assertEquals("square", cover.width, cover.height, 1f)
        assertTrue("the cover leaves room under it: ${cover.height}", cover.height <= 360 * 3 * 0.6f + 1)
        assertEquals("the words start where the cover ends", cover.right, words.left, 1f)
        assertEquals("and take the rest", header.right, words.right, 1f)
        assertEquals("centred on it", cover.center.y, words.center.y, 1f)
    }

    @Test @Config(qualifiers = UPRIGHT)
    fun `upright the cover is as wide as the page and the words are under it`() {
        showHeader()
        val (header, cover, words) = listOf("header", "cover", "words").map(::boxOf)
        assertEquals(header.width, cover.width, 1f)
        assertEquals("square", cover.width, cover.height, 1f)
        assertEquals(cover.bottom, words.top, 1f)
        assertEquals(header.width, words.width, 1f)
    }

    /** The rows a list of [count] tiles takes, three across upright. */
    private fun rowsOf(count: Int): List<List<Rect>> {
        rule.setContent {
            TileRows((1..count).toList(), columns = 3, gap = 10.dp, rowGap = 10.dp) { n, modifier ->
                Box(modifier.height(40.dp).testTag("tile $n"))
            }
        }
        return (1..count).map { boxOf("tile $it") }.groupBy { it.top }.values.toList()
    }

    @Test @Config(qualifiers = UPRIGHT)
    fun `tiles go as many across as they were upright`() {
        val rows = rowsOf(7)
        assertEquals(listOf(3, 3, 1), rows.map { it.size })
        assertEquals("the last one is no wider", rows.first().first().width, rows.last().single().width, 1f)
    }

    @Test @Config(qualifiers = SIDEWAYS)
    fun `tiles go more across on its side`() {
        val rows = rowsOf(7)
        assertEquals(listOf(6, 1), rows.map { it.size })
        assertEquals("the last one is no wider", rows.first().first().width, rows.last().single().width, 1f)
    }

    /** What a swipe up scrolls a [tall] dp column by, in a room 200 dp high. */
    private fun scrolledBy(tall: Int): Int {
        val state = ScrollState(0)
        rule.setContent {
            Box(Modifier.size(300.dp, 200.dp).testTag("room")) {
                Column(Modifier.scrollsWhenCut(state)) { Box(Modifier.fillMaxWidth().height(tall.dp)) }
            }
        }
        rule.waitForIdle()
        assertEquals(tall > 200, state.isCut)
        rule.onNodeWithTag("room").performTouchInput { swipeUp() }
        rule.waitForIdle()
        return state.value
    }

    @Test @Config(qualifiers = SIDEWAYS)
    fun `what is cut scrolls`() = assertTrue(scrolledBy(tall = 320) > 0)

    @Test @Config(qualifiers = SIDEWAYS)
    fun `what fits stays still`() = assertEquals(0, scrolledBy(tall = 180))

    @Test fun `nothing counts as cut before it is measured`() = assertFalse(ScrollState(0).isCut)
}
