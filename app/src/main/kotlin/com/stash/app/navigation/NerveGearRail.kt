package com.stash.app.navigation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.stash.app.R
import com.stash.core.ui.ambient.rememberReducedMotion
import com.stash.core.ui.nervegear.NerveGearMenuButton
import com.stash.core.ui.theme.StashTheme

/** Settings › Appearance › Menu names, for the menu and the section pages: fantasy names unless turned off. */
val LocalFantasyMenuNames = compositionLocalOf { true }

/** DESIGN.md: 56–64 dp wide on a phone. */
private val RailWidth = 64.dp

/** Folded away: a strip wide enough to find with a thumb, the whole height of it one button. */
private val FoldedWidth = 28.dp

/** Within DESIGN.md's 160–240 ms; none under reduced motion. */
private const val FOLD_MS = 200

/**
 * The NerveGear menu: the six sections as a vertical column of circular icons beside the page, which keeps the rest of
 * the width (DESIGN.md). It folds into a thin strip for a small screen and opens again from it. Its items scroll when
 * the window is too short for all six (a phone in landscape), and the lit one is brought into sight.
 */
@Composable
fun NerveGearRail(
    currentTab: TopLevelDestination?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onNavigate: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val width by animateDpAsState(
        targetValue = if (expanded) RailWidth else FoldedWidth,
        animationSpec = tween(if (reducedMotion) 0 else FOLD_MS),
        label = "nerveGearRail",
    )
    val border = StashTheme.extendedColors.glassBorderBright
    // The theme's surface; a touch see-through when folded, so the strip reads as a handle over the page.
    val panel = MaterialTheme.colorScheme.surface.copy(alpha = if (expanded) 1f else 0.9f)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fantasy = LocalFantasyMenuNames.current
    Box(
        modifier
            .width(width)
            .fillMaxHeight()
            .drawBehind {
                drawRect(color = panel)
                // The panel's fine edge on the page's side (DESIGN.md: clean windows with a thin border).
                val x = if (rtl) 0f else size.width
                drawLine(border, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
            },
    ) {
        if (expanded) {
            val lit = remember { BringIntoViewRequester() }
            LaunchedEffect(currentTab) {
                // A frame first, so the items are laid out and the scroll lands on this one.
                withFrameNanos { }
                lit.bringIntoView()
            }
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp)
                        .selectableGroup(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TopLevelDestination.entries.forEach { dest ->
                        NerveGearMenuButton(
                            icon = dest.icon,
                            label = stringResource(dest.label(fantasy)),
                            selected = dest == currentTab,
                            onClick = { onNavigate(dest) },
                            modifier = if (dest == currentTab) Modifier.bringIntoViewRequester(lit) else Modifier,
                        )
                    }
                }
                val hide = stringResource(R.string.nav_menu_hide)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(onClickLabel = hide, role = Role.Button) { onExpandedChange(false) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = hide,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        } else {
            val show = stringResource(R.string.nav_menu_show)
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .clickable(onClickLabel = show, role = Role.Button) { onExpandedChange(true) },
                contentAlignment = Alignment.TopCenter,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = show,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp).size(24.dp),
                )
            }
        }
    }
}

