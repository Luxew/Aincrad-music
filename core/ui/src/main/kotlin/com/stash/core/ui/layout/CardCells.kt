package com.stash.core.ui.layout

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How many things at least [each] wide, [gap] apart, fit across [width]; never fewer than [least]. */
fun howManyFit(width: Dp, each: Dp, gap: Dp, least: Int): Int = maxOf(least, ((width + gap) / (each + gap)).toInt())

/**
 * A grid of cards: two across on a phone held upright, however narrow, and as many more as fit at [card] wide when it is
 * on its side.
 */
data class CardCells(private val card: Dp = 140.dp) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val across = howManyFit(availableSize.toDp(), card, spacing.toDp(), least = 2)
        val room = availableSize - spacing * (across - 1)
        return List(across) { room / across + if (it < room % across) 1 else 0 }
    }
}
