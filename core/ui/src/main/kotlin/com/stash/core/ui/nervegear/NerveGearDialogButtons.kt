package com.stash.core.ui.nervegear

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * A dialog's confirm button, NerveGear's blue (DESIGN.md) with a ring before its label. Takes the place of the
 * `TextButton` in an `AlertDialog`'s confirm slot, with the same arguments. Blue with a ring for yes and magenta
 * with a cross for no, so the two never rest on colour alone.
 *
 * [destructive] marks an action that deletes, removes or disconnects. It stays blue, since blue is "yes" and
 * magenta is "no" all over the app, and gets a warning sign in place of the ring: Stash marked these with red text
 * alone, and red beside the magenta cancel would read as a second cancel.
 */
@Composable
fun NerveGearConfirmButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    NerveGearDialogButton(NerveGearPalette.ConfirmFill, NerveGearPalette.ConfirmEdge, onClick, modifier, enabled) {
        // The label says what happens; the marks are decoration, and TalkBack skips them.
        if (destructive) {
            Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(MarkSize))
        } else {
            Mark { ink ->
                val stroke = 2.dp.toPx()
                drawCircle(ink, radius = (size.minDimension - stroke) / 2f, style = Stroke(stroke))
            }
        }
        Spacer(Modifier.width(8.dp))
        content()
    }
}

/**
 * A dialog's cancel button, NerveGear's magenta with a cross before its label. Takes the place of the `TextButton`
 * that closes a dialog unchanged.
 */
@Composable
fun NerveGearCancelButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    NerveGearDialogButton(NerveGearPalette.Cancel, NerveGearPalette.CancelEdge, onClick, modifier, enabled) {
        Mark { ink ->
            val stroke = 2.dp.toPx()
            val inset = size.minDimension * 0.18f
            drawLine(ink, Offset(inset, inset), Offset(size.width - inset, size.height - inset), stroke, StrokeCap.Round)
            drawLine(ink, Offset(size.width - inset, inset), Offset(inset, size.height - inset), stroke, StrokeCap.Round)
        }
        Spacer(Modifier.width(8.dp))
        content()
    }
}

private val MarkSize = 16.dp

/** A button's mark (the confirm ring, the cancel cross), drawn in the button's content colour. */
@Composable
private fun Mark(draw: DrawScope.(ink: Color) -> Unit) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(MarkSize)) { draw(ink) }
}

@Composable
private fun NerveGearDialogButton(
    fill: Color,
    edge: Color,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = fill,
            // White on both fills: 5.26:1 on the confirm blue and 6.1:1 on the magenta.
            contentColor = Color.White,
            disabledContainerColor = onSurface.copy(alpha = 0.12f),
            disabledContentColor = onSurface.copy(alpha = 0.38f),
        ),
        // The fills are too close to the dark panel to stand out by themselves.
        border = if (dark && enabled) BorderStroke(1.dp, edge) else null,
        content = content,
    )
}
