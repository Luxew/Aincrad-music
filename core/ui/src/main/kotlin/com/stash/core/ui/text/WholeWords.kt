package com.stash.core.ui.text

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints

/**
 * A label in a slot that can't get wider (an entry of the menu, an action of a bar): it grows with the phone's font only
 * while its words fit whole, in up to [maxLines] lines, and never gets smaller than at the normal font. So "Biblioteca"
 * stays "Biblioteca" at the largest font instead of "Bibli…" or "Bibliot / eca". A word too wide for the slot even at the
 * normal font breaks with a hyphen. Measured before it's drawn. At the normal font it is a plain [Text]. Can't be asked
 * for its intrinsic size (it is a [BoxWithConstraints]).
 */
@Composable
fun WholeWordsText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = 1,
    textAlign: TextAlign = TextAlign.Center,
) {
    BoxWithConstraints(modifier, contentAlignment = if (textAlign == TextAlign.Center) Alignment.TopCenter else Alignment.TopStart) {
        val measurer = rememberTextMeasurer(cacheSize = 4)
        val density = LocalDensity.current
        val room = constraints.maxWidth
        val base = style.copy(hyphens = Hyphens.Auto)
        val fitted = remember(text, base, maxLines, room, density) {
            if (density.fontScale <= 1f) return@remember base
            val widest = text.split(' ').filter { it.isNotEmpty() }
                .maxOfOrNull { measurer.measure(it, base, maxLines = 1, softWrap = false).size.width } ?: 0
            shrinkWhileCut(
                base = base,
                from = fitWidest(base, widest, room, density.fontScale),
                fontScale = density.fontScale,
            ) { smaller ->
                val layout = measurer.measure(
                    text = text,
                    style = smaller,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = maxLines,
                    constraints = Constraints(maxWidth = room),
                )
                layout.isLineEllipsized(layout.lineCount - 1) ||
                    splitsAWord(text, (0 until layout.lineCount - 1).map { layout.getLineEnd(it) })
            }
        }
        Text(
            text = text,
            style = fitted,
            color = color,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * [style] made just small enough for a word [widest] px wide to fit [room] px, never below its size at the default
 * font ([fontScale] 1); as it is when the word fits already.
 */
fun fitWidest(style: TextStyle, widest: Int, room: Int, fontScale: Float): TextStyle {
    if (widest <= room || widest <= 0) return style
    // Width follows size; a hair under, so rounding never tips the word back over
    val scale = (room.toFloat() / widest * 0.98f).coerceIn(minOf(1f, 1f / fontScale), 1f)
    return style.scaled(scale)
}

/**
 * [from] made 5 % smaller at a time while [cuts] says the text laid out in it still cuts a word, never below [base]'s
 * size at the default font ([fontScale] 1), so at the default font it never shrinks at all.
 */
fun shrinkWhileCut(base: TextStyle, from: TextStyle, fontScale: Float, cuts: (TextStyle) -> Boolean): TextStyle {
    val floor = base.fontSize.value * minOf(1f, 1f / fontScale)
    var style = from
    while (cuts(style) && style.fontSize.value * SHRINK_STEP >= floor) {
        style = style.scaled(SHRINK_STEP)
    }
    return style
}

private const val SHRINK_STEP = 0.95f

/** The space between the letters shrinks with them: left as it is, a long word stays wider than its new size says. */
private fun TextStyle.scaled(by: Float): TextStyle = copy(
    fontSize = fontSize * by,
    lineHeight = lineHeight * by,
    letterSpacing = if (letterSpacing.isSp) letterSpacing * by else letterSpacing,
)

/**
 * Whether [text] laid out in lines ending at [lineEnds] (each line's end but the last, as offsets into [text]) cuts a
 * word in two: a line that ends between two letters. A break at a space, or after a hyphen ("Hip-|hop"), is not.
 */
fun splitsAWord(text: String, lineEnds: List<Int>): Boolean =
    lineEnds.any { end -> end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit() }
