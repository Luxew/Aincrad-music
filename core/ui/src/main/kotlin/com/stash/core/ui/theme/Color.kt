package com.stash.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ── Brand constants (shared by both themes) ────────────────────────────────
val StashPurple = Color(0xFF8B5CF6)
val StashPurpleLight = Color(0xFFA78BFA)
val StashPurpleDark = Color(0xFF7C3AED)
val StashCyan = Color(0xFF06B6D4)
val StashCyanLight = Color(0xFF22D3EE)
val StashCyanDark = Color(0xFF0891B2)
val StashSpotifyGreen = Color(0xFF1DB954)
val StashYouTubeRed = Color(0xFFFF0033)
// Last.fm brand red — the Sync-tab Last.fm source card's brand bar (issue #255).
val StashLastfmRed = Color(0xFFD51007)
val StashError = Color(0xFFEF4444)
val StashWarning = Color(0xFFF59E0B)
val StashSuccess = Color(0xFF10B981)

// ── Dark theme palette: NerveGear "Black Swordsman" (docs/DESIGN.md) ───────
//
// Background, panel and text are DESIGN.md's; the other tiers are derived in the same blue-night hue.
// Every ground keeps the accent rules of AccentRoles.kt with the headroom Stash's grounds had: the
// text holds 13:1 or more and the secondary text 6.7:1 or more on every base, so the album wash
// keeps its full strength.
val StashBackground = Color(0xFF0B1119)            // DESIGN.md background
val StashSurface = Color(0xFF19232E)               // DESIGN.md panel
val StashElevatedSurface = Color(0xFF212C38)       // raised elements, a step above the panel

// ── AMOLED (pure-black dark) ───────────────────────────────────────────────
// Backgrounds and surfaces go to true #000000 so OLED pixels switch off;
// only the raised-container tier keeps a dim lift for hierarchy. Off by default in Aincrad Music,
// so the dark theme shows Black Swordsman (owner's decision, 16 December 2026).
val StashAmoledSurfaceHigh = Color(0xFF111821)
val StashTextPrimary = Color(0xFFF2F6FA)           // DESIGN.md text
val StashTextSecondary = Color(0xFFA8B5C1)
val StashTextTertiary = Color(0xFF6E7D8B)
val StashGlassBackground = Color(0x0AFFFFFF)
val StashGlassBackgroundHover = Color(0x14FFFFFF)
val StashGlassBorder = Color(0x0FFFFFFF)
val StashGlassBorderBright = Color(0x24FFFFFF)

/**
 * The edge of a control on the dark grounds: an outlined button, an unselected chip, a text field, an off switch.
 * WCAG 1.4.11 asks 3:1 of it: 4.1:1 on the panel, and 3.1:1 or more on every other ground of both dark themes. The glass
 * borders above give 1.6:1 and 1.2:1 there: enough for a card or a divider, not to tell where a button is.
 */
val StashControlEdge = Color(0xFF75838F)

// ── Light theme palette: NerveGear "Aincrad Original" (docs/DESIGN.md) ─────
//
// Background, panel and text are DESIGN.md's. Its secondary #65727A holds only 4.45:1 on the
// #F1F3F5 background, under WCAG AA, so the same hue is darkened to #505C64 (6.2:1 there, 5.8:1 on
// the raised tier). The glass tints are the text colour at low alpha; the border lands on DESIGN.md's
// #CDD5DB over the background.
val StashBackgroundLight = Color(0xFFF1F3F5)       // DESIGN.md background
val StashSurfaceLight = Color(0xFFFFFFFF)          // DESIGN.md panel
val StashElevatedSurfaceLight = Color(0xFFE8ECEF)  // raised elements, a step below the background
val StashTextPrimaryLight = Color(0xFF343D43)      // DESIGN.md text
val StashTextSecondaryLight = Color(0xFF505C64)    // DESIGN.md secondary, darkened for 4.5:1
val StashTextTertiaryLight = Color(0xFF727E86)     // lightest tier, for metadata
val StashGlassBackgroundLight = Color(0x0F343D43)  // 6% of the text colour
val StashGlassBackgroundHoverLight = Color(0x1A343D43)
val StashGlassBorderLight = Color(0x2B343D43)      // 17%: #CDD5DB-like over the background
val StashGlassBorderBrightLight = Color(0x40343D43)

/**
 * [StashControlEdge] for the light grounds (owner's decision, 26 December 2026): 4.2:1 on the white panel, 3.1:1 or more
 * on every other ground. DESIGN.md's #CDD5DB stays the border of windows, cards and dividers.
 */
val StashControlEdgeLight = Color(0xFF727E86)

@Immutable
data class StashExtendedColors(
    val spotifyGreen: Color = StashSpotifyGreen,
    val youtubeRed: Color = StashYouTubeRed,
    val lastfmRed: Color = StashLastfmRed,
    val cyan: Color = StashCyan,
    val cyanLight: Color = StashCyanLight,
    val cyanDark: Color = StashCyanDark,
    val purpleLight: Color = StashPurpleLight,
    val purpleDark: Color = StashPurpleDark,
    val elevatedSurface: Color = StashElevatedSurface,
    val glassBackground: Color = StashGlassBackground,
    val glassBackgroundHover: Color = StashGlassBackgroundHover,
    val glassBorder: Color = StashGlassBorder,
    val glassBorderBright: Color = StashGlassBorderBright,
    val textTertiary: Color = StashTextTertiary,
    val warning: Color = StashWarning,
    val success: Color = StashSuccess,
)

/** Dark-theme instance of extended colors (current default). */
val StashExtendedColorsDark = StashExtendedColors()

/** Light-theme instance of extended colors — cream/lavender palette. */
val StashExtendedColorsLight = StashExtendedColors(
    elevatedSurface = StashElevatedSurfaceLight,
    glassBackground = StashGlassBackgroundLight,
    glassBackgroundHover = StashGlassBackgroundHoverLight,
    glassBorder = StashGlassBorderLight,
    glassBorderBright = StashGlassBorderBrightLight,
    textTertiary = StashTextTertiaryLight,
    // Brand colors (spotify/youtube/cyan/purple variants) stay identical —
    // they're identity markers, not theme-dependent.
)

val LocalStashColors = staticCompositionLocalOf { StashExtendedColorsDark }
