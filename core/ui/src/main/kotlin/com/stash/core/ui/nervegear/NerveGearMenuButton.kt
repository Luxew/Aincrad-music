package com.stash.core.ui.nervegear

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stash.core.ui.ambient.rememberReducedMotion

/** How long a selection takes to move (DESIGN.md: panel animations 160–240 ms); none under reduced motion. */
private const val SELECT_MS = 200

/**
 * An inactive NerveGear circle, under a white glyph. Charcoal on Aincrad Original, as on the reference sheet's dark
 * buttons (9.2:1 for the glyph). On Black Swordsman charcoal all but vanishes into the panel (1.7:1), so it is the
 * lighter grey there (3.4:1 against the panel, 4.8:1 for the glyph).
 */
@Composable
fun nerveGearInactiveFill(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) NerveGearPalette.IconInactive else NerveGearPalette.Charcoal

/**
 * One entry of the NerveGear menu: a circle holding the glyph, grey when inactive; gold with a second ring around it
 * when selected, the label in bold under it. Selection is the ring and the weight as well as the colour, and the
 * entry is announced as a selected tab. 48 dp of circle area, the minimum touch target.
 */
@Composable
fun NerveGearMenuButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val reducedMotion = rememberReducedMotion()
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else SELECT_MS),
        label = "nerveGearSelect",
    )
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val ring = if (dark) NerveGearPalette.Gold else NerveGearPalette.GoldDeep
    val fill = lerp(nerveGearInactiveFill(), NerveGearPalette.Gold, progress)
    val glyph = lerp(NerveGearPalette.OriginalPanel, NerveGearPalette.Charcoal, progress)
    Column(
        modifier = modifier
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .semantics(mergeDescendants = true) { if (!showLabel) contentDescription = label }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val centre = size.minDimension / 2f
                if (progress > 0f) {
                    val stroke = 2.dp.toPx()
                    drawCircle(
                        color = ring,
                        radius = centre - stroke / 2f,
                        alpha = progress,
                        style = Stroke(width = stroke),
                    )
                }
                drawCircle(color = fill, radius = 18.dp.toPx())
            }
            Icon(imageVector = icon, contentDescription = null, tint = glyph, modifier = Modifier.size(20.dp))
        }
        if (showLabel) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(60.dp),
            )
        }
    }
}
