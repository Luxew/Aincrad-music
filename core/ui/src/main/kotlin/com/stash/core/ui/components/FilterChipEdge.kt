package com.stash.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/**
 * A filter chip's edge. Material gives a selected chip none and leaves its fill to say so, but a fill in the album's
 * colour can be as low as 1.6:1 against the page, fainter than the 3:1 edge of the chips around it. The selected chip
 * gets an edge in the accent (4.5:1 or more on every ground), so it always leads.
 */
@Composable
fun filterChipEdge(selected: Boolean, enabled: Boolean = true): BorderStroke =
    FilterChipDefaults.filterChipBorder(
        enabled = enabled,
        selected = selected,
        selectedBorderColor = MaterialTheme.colorScheme.primary,
        selectedBorderWidth = 1.dp,
    )
