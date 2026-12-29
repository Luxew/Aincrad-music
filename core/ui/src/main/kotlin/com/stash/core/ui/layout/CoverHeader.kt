package com.stash.core.ui.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The most of the window's height a cover takes, so its page's name and buttons are on screen with it. */
private const val COVER_HEIGHT_SHARE = 0.6f

/** The most of the page's width a cover takes with the words beside it. */
private const val COVER_WIDTH_SHARE = 0.4f

/**
 * The top of an album, a playlist or a mix. [content] is two things: its cover, then its words and buttons. The cover is
 * as wide as the page with the words under it; on a phone on its side, where that cover would be twice as tall as the
 * screen, they go side by side.
 *
 * The cover is given its size, [aspectRatio] wide for each 1 tall; the words are as tall as they need to be.
 */
@Composable
fun CoverHeader(modifier: Modifier = Modifier, aspectRatio: Float = 1f, content: @Composable () -> Unit) {
    val beside = windowShape() == WindowShape.SIDEWAYS
    val tallest = (LocalConfiguration.current.screenHeightDp * COVER_HEIGHT_SHARE).dp
    // On a page drawn under the status bar, the words would start behind it (the cover above them is there on purpose).
    val clear = if (beside) Modifier.statusBarsPadding() else Modifier
    Layout(content = content, modifier = modifier.fillMaxWidth().then(clear)) { measurables, constraints ->
        val width = constraints.maxWidth
        val tallestPx = tallest.roundToPx()
        val coverWidth = if (beside) minOf(width * COVER_WIDTH_SHARE, tallestPx * aspectRatio).roundToInt() else width
        val coverHeight = minOf((coverWidth / aspectRatio).roundToInt(), tallestPx)
        val cover = measurables[0].measure(Constraints.fixed(coverWidth, coverHeight))
        val wordsWidth = if (beside) width - coverWidth else width
        val words = measurables[1].measure(Constraints(minWidth = wordsWidth, maxWidth = wordsWidth))
        val height = if (beside) maxOf(coverHeight, words.height) else coverHeight + words.height
        layout(width, height) {
            cover.placeRelative(0, 0)
            if (beside) words.placeRelative(coverWidth, (height - words.height) / 2) else words.placeRelative(0, coverHeight)
        }
    }
}

/** The cover of a [CoverHeader] fading into the page over the words under it. With the words beside it, it doesn't. */
@Composable
fun BoxScope.CoverFade() {
    if (windowShape() == WindowShape.SIDEWAYS) return
    Box(
        Modifier
            .fillMaxWidth()
            .height(160.dp)
            .align(Alignment.BottomCenter)
            .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))),
    )
}
