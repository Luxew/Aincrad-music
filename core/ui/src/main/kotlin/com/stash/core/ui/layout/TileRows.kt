package com.stash.core.ui.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The width a phone held upright gives a page's tiles; shared between its columns, how narrow a tile may be. */
private val UprightWidth = 336.dp

/**
 * [items] in rows of equal tiles, for a short list on a page that scrolls as one: [columns] across on a phone held
 * upright, and as many more as fit on its side, so a tile stays about as big as it was. The last row's keep their width.
 */
@Composable
fun <T> TileRows(
    items: List<T>,
    columns: Int,
    gap: Dp,
    rowGap: Dp,
    modifier: Modifier = Modifier,
    tile: @Composable (T, Modifier) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val across = howManyFit(maxWidth, UprightWidth / columns, gap, least = columns)
        Column(verticalArrangement = Arrangement.spacedBy(rowGap)) {
            items.chunked(across).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { tile(it, Modifier.weight(1f)) }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
