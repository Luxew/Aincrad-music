package com.stash.core.ui.text

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/*
 * What a screen needs to hold its words at the largest font a phone offers (Android goes up to 2.0): room that grows
 * with them, one line more where one no longer does, and a way to scroll to what is pushed off the screen. At the normal
 * font none of it changes anything.
 */

/** Android's "Large" font: from here on, a line that held a whole name at the normal size usually cuts it. */
private const val LARGE_FONT = 1.3f

/** The lines a text that takes [lines] at the normal font gets: one more when the phone's font is large. */
@Composable
@ReadOnlyComposable
fun linesForFont(lines: Int = 1): Int = if (LocalDensity.current.fontScale >= LARGE_FONT) lines + 1 else lines

/**
 * Exactly [normal] tall until the phone's font is bigger than normal; then at least that, so the words inside aren't cut.
 * For Material buttons shorter than a 48 dp touch target: with a plain `heightIn` they would be laid out 48 dp tall at
 * every font. Anything taller just takes `heightIn(min = …)`.
 */
@Composable
fun Modifier.heightForFont(normal: Dp): Modifier =
    if (LocalDensity.current.fontScale > 1f) heightIn(min = normal) else height(normal)

/**
 * How tall one line of [lineHeight] is drawn, for letters of [fontSize]. With a large font it isn't `lineHeight.toDp()`:
 * Android makes a big number grow less than a small one, and Compose keeps the line in proportion to its letters instead.
 */
fun Density.drawnLine(fontSize: TextUnit, lineHeight: TextUnit): Dp = fontSize.toDp() * (lineHeight.value / fontSize.value)

/** Lets a sheet's column scroll when its words make it taller than the screen, so its last options can be reached. */
@Composable
fun Modifier.scrollsIfTall(): Modifier = verticalScroll(rememberScrollState())

/**
 * A dialog's `text` that scrolls when it is taller than the room the title and the buttons leave it: Material cuts it
 * there otherwise. Used as `text = scrollingText { … }`.
 */
fun scrollingText(content: @Composable () -> Unit): @Composable () -> Unit = {
    Column(Modifier.scrollsIfTall()) { content() }
}
