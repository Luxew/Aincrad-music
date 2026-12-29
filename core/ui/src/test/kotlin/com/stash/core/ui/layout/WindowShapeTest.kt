package com.stash.core.ui.layout

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the app's window has room for, and how many cards go across it. */
class WindowShapeTest {

    @Test fun `a phone held upright is tall, whatever its size`() {
        for ((width, height) in listOf(320 to 520, 360 to 640, 411 to 891, 480 to 1040)) {
            assertEquals("$width x $height", WindowShape.TALL, WindowShape.of(width, height))
        }
    }

    @Test fun `a phone on its side is sideways`() {
        for ((width, height) in listOf(592 to 336, 640 to 360, 800 to 360, 891 to 411)) {
            assertEquals("$width x $height", WindowShape.SIDEWAYS, WindowShape.of(width, height))
        }
    }

    @Test fun `half a split screen is short`() = assertEquals(WindowShape.SHORT, WindowShape.of(411, 420))

    @Test fun `a tablet is tall on its side too`() = assertEquals(WindowShape.TALL, WindowShape.of(1280, 800))

    @Test fun `cards go two across upright and more on its side`() {
        for (width in listOf(280, 320, 371, 440)) assertEquals("$width", 2, howManyFit(width.dp, 140.dp, 12.dp, least = 2))
        assertEquals(4, howManyFit(690.dp, 140.dp, 12.dp, least = 2))
    }

    @Test fun `the cards and their gaps fill the grid to the pixel`() {
        for (width in listOf(840, 1_111, 2_063)) {
            val sizes = CardCells().sizes(width, spacing = 36)
            assertEquals("$width", width, sizes.sum() + 36 * (sizes.size - 1))
        }
        assertEquals(2, CardCells().sizes(960, spacing = 36).size)
        assertEquals(4, CardCells().sizes(2_063, spacing = 36).size)
    }

    /** The columns of a grid [width] px across, at 3 px a dp. */
    private fun GridCells.sizes(width: Int, spacing: Int): List<Int> = with(Density(3f)) { calculateCrossAxisCellSizes(width, spacing) }
}
