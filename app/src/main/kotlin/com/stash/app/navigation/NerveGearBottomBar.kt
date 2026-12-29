package com.stash.app.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.stash.core.ui.nervegear.NerveGearMenuButton
import com.stash.core.ui.theme.StashTheme

/**
 * The NerveGear menu as a bar along the bottom, under the mini player: Settings › Appearance › Menu position (owner,
 * 17 December 2026). The same six buttons as [NerveGearRail], side by side, on the theme's panel with a fine edge on
 * the page's side (DESIGN.md: clean windows with a thin border). The panel runs down under the system bar to the
 * screen's edge; the buttons keep clear of it, and of a side system bar or a camera cutout. Not on a phone on its side:
 * there the menu is [NerveGearRail] whatever the setting says.
 */
@Composable
fun NerveGearBottomBar(
    currentTab: TopLevelDestination?,
    onNavigate: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val panel = MaterialTheme.colorScheme.surface
    val border = StashTheme.extendedColors.glassBorderBright
    val fantasy = LocalFantasyMenuNames.current
    Row(
        modifier
            .fillMaxWidth()
            // Drawn before the insets pad it, so over the bar's whole height, system bar included.
            .drawBehind {
                drawRect(color = panel)
                drawLine(border, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            .padding(vertical = 4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopLevelDestination.entries.forEach { dest ->
            NerveGearMenuButton(
                icon = dest.icon,
                label = stringResource(dest.label(fantasy)),
                selected = dest == currentTab,
                onClick = { onNavigate(dest) },
                // Each its sixth of the width, the whole of it a touch target.
                modifier = Modifier.weight(1f),
            )
        }
    }
}
