package com.stash.core.ui.nervegear

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertWithMessage
import com.stash.core.ui.ambient.contrastRatio
import com.stash.core.ui.theme.StashAmoledColorScheme
import com.stash.core.ui.theme.StashDarkColorScheme
import com.stash.core.ui.theme.StashLightColorScheme
import org.junit.Test

/** WCAG 1.4.11: a dialog's confirm and cancel buttons stand out from the panel, 3:1 or more, in every theme. */
class NerveGearDialogEdgeTest {

    /** Where a dialog or a sheet puts its buttons. */
    private fun ColorScheme.panels() = listOf(
        surface, surfaceContainerLow, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest,
    )

    private fun assertStandsOut(what: String, colour: Color, scheme: ColorScheme) {
        assertWithMessage(what).that(scheme.panels().minOf { contrastRatio(colour, it) }).isAtLeast(3.0)
    }

    @Test fun `on the dark themes the edge stands out`() {
        for ((theme, scheme) in listOf("Black Swordsman" to StashDarkColorScheme, "pure black" to StashAmoledColorScheme)) {
            assertStandsOut("confirm edge on $theme", NerveGearPalette.ConfirmEdge, scheme)
            assertStandsOut("cancel edge on $theme", NerveGearPalette.CancelEdge, scheme)
        }
    }

    @Test fun `on the light theme the fill does, with no edge`() {
        assertStandsOut("confirm fill", NerveGearPalette.ConfirmFill, StashLightColorScheme)
        assertStandsOut("cancel fill", NerveGearPalette.Cancel, StashLightColorScheme)
    }

    @Test fun `the white label still reads on both fills`() {
        for ((name, fill) in listOf("confirm" to NerveGearPalette.ConfirmFill, "cancel" to NerveGearPalette.Cancel)) {
            assertWithMessage(name).that(contrastRatio(Color.White, fill)).isAtLeast(4.5)
        }
    }
}
