package com.stash.core.ui.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration

/** Android's compact height: every phone on its side is under it, and no phone held upright is. */
private const val SHORT_HEIGHT_DP = 480

/** The least width two things side by side need, each about as wide as half a phone held upright and then some. */
private const val BESIDE_WIDTH_DP = 560

/** What the app's window has room for. A phone on its side is [SIDEWAYS]; a split screen can be just [SHORT]. */
enum class WindowShape {
    /** The height of a phone held upright, or more: one thing above the other, as every screen is drawn. */
    TALL,

    /** Too short for that, and too narrow for two things side by side: one above the other, and it scrolls. */
    SHORT,

    /** Short and wide: what goes one above the other in a tall window goes side by side. */
    SIDEWAYS,
    ;

    companion object {
        fun of(widthDp: Int, heightDp: Int): WindowShape = when {
            heightDp >= SHORT_HEIGHT_DP -> TALL
            widthDp >= BESIDE_WIDTH_DP -> SIDEWAYS
            else -> SHORT
        }
    }
}

/** The [WindowShape] of the window this is drawn in. It follows the app's own interface size, which restates the window's. */
@Composable
@ReadOnlyComposable
fun windowShape(): WindowShape = LocalConfiguration.current.let { WindowShape.of(it.screenWidthDp, it.screenHeightDp) }

/**
 * Lets a column scroll only while it is taller than its room. The rest of the time it takes no drags, so they reach what
 * it sits on: the player's sheet, which a drag closes, or a card story, which it dismisses.
 */
@Composable
fun Modifier.scrollsWhenCut(state: ScrollState = rememberScrollState()): Modifier =
    verticalScroll(state, enabled = state.isCut)

/** Whether what scrolls with this state is taller than its room; false until it has been measured. */
val ScrollState.isCut: Boolean get() = maxValue in 1 until Int.MAX_VALUE
