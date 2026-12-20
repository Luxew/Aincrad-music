package com.stash.core.ui.ambient

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parity with stash-web player/src/lib/ui/palette.ts `wordmarkInk` (the expected hexes were produced by the
 * web code itself, scratchpad pal2.mts / pal3.mts), plus the contrast floor it promises. Aincrad Music
 * draws on NerveGear's grounds (Black Swordsman, Aincrad Original), so the three cases that sit on the
 * contrast edge step one further than on Stash's grounds; their hexes are recomputed with the same rule.
 * The light ink is Aincrad Original's text (#343d43) since block C.3, not the web's aubergine, so the light cases
 * are recomputed with the same rule too (where the mood is known), or checked by what the rule promises.
 */
class WordmarkInkTest {

    private fun solid(r: Int, g: Int, b: Int, n: Int = 400) =
        IntArray(n) { (0xFF shl 24) or (r shl 16) or (g shl 8) or b }

    private fun hex(c: Color): String = "#%02x%02x%02x".format(
        Math.round(c.red * 255), Math.round(c.green * 255), Math.round(c.blue * 255),
    )

    @Test fun `no palette is the plain ink`() {
        assertEquals("#ffffff", hex(wordmarkInk(null, light = false)))
        assertEquals("#343d43", hex(wordmarkInk(null, light = true)))
    }

    @Test fun `a playing song tints the wordmark as the web does`() {
        val orange = ambientPaletteFromPixels(solid(226, 115, 58))!!
        assertEquals("#f9cdb6", hex(wordmarkInk(orange, light = false)))
        assertTinted(orange)
        val teal = ambientPaletteFromPixels(solid(20, 163, 148))!!
        assertEquals("#b4faf3", hex(wordmarkInk(teal, light = false)))
        assertTinted(teal)
        val yellow = ambientPaletteFromPixels(solid(240, 220, 40))!!
        assertEquals("#fdf5b2", hex(wordmarkInk(yellow, light = false)))
        assertTinted(yellow)
        // The idle palette is neutral since D9: 60 % toward its grey inks.
        assertEquals("#e8e8e8", hex(wordmarkInk(AmbientPalette.Default, light = false)))
        assertEquals("#434749", hex(wordmarkInk(AmbientPalette.Default, light = true)))
    }

    /** On light a playing song moves the ink off the plain ink, and the result still holds 4.5:1 on every light ground. */
    private fun assertTinted(p: AmbientPalette) {
        val ink = wordmarkInk(p, light = true)
        assertTrue("tinted on light: ${hex(ink)}", hex(ink) != hex(WordmarkPlainLight))
        for (bg in WordmarkBasesLight) assertTrue("${hex(ink)} on ${hex(bg)}", contrastRatio(ink, bg) >= 4.5)
    }

    @Test fun `a mood too dark for the dark bases steps back toward white`() {
        // 60 % toward navy fails 4.5:1 on the dark bases, and so do 55 % and 50 % on Black Swordsman's
        // panel (#19232e); 45 % holds.
        val navy = AmbientPalette.Default.copy(textDark = Color(0xFF000080))
        assertEquals("#8c8cc6", hex(wordmarkInk(navy, light = false)))
        // A darker-grey mood: 60 % fails on the panel by a little, 55 % holds.
        val slate = AmbientPalette.Default.copy(textDark = Color(0xFF303040))
        assertEquals("#8d8d96", hex(wordmarkInk(slate, light = false)))
    }

    @Test fun `a mood too pale for the light bases steps back toward the dark ink`() {
        val pale = AmbientPalette.Default.copy(textLight = Color(0xFFF0F0A0))
        assertEquals("#636a5a", hex(wordmarkInk(pale, light = true)))
        val white = AmbientPalette.Default.copy(textLight = Color.White)
        // From Aincrad Original's text (#343d43), both pale moods step back to 25 % before they hold 4.5:1.
        assertEquals("#676e72", hex(wordmarkInk(white, light = true)))
    }

    @Test fun `every tint holds 4 point 5 to 1 on every base it sits on`() {
        val covers = listOf(
            intArrayOf(226, 115, 58), intArrayOf(20, 163, 148), intArrayOf(240, 220, 40),
            intArrayOf(150, 120, 230), intArrayOf(40, 60, 200), intArrayOf(250, 250, 120),
        )
        for (c in covers) {
            val p = ambientPaletteFromPixels(solid(c[0], c[1], c[2]))!!
            for (light in listOf(false, true)) {
                val ink = wordmarkInk(p, light)
                for (bg in if (light) WordmarkBasesLight else WordmarkBasesDark) {
                    assertTrue("${c.toList()} light=$light on ${hex(bg)}", contrastRatio(ink, bg) >= 4.5)
                }
            }
        }
    }

    @Test fun `contrast ratio follows WCAG`() {
        assertEquals(21.0, contrastRatio(Color.White, Color.Black), 0.01)
        assertEquals(1.0, contrastRatio(Color(0xFF777777), Color(0xFF777777)), 0.0001)
        // symmetric
        assertEquals(contrastRatio(Color.White, Color(0xFF8B5CF6)), contrastRatio(Color(0xFF8B5CF6), Color.White), 0.0001)
    }
}
