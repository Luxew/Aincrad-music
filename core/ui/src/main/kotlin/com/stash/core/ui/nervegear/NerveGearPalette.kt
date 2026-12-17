package com.stash.core.ui.nervegear

import androidx.compose.ui.graphics.Color

/**
 * NerveGear UI's colours, as docs/DESIGN.md names them. Link Start draws with them now; the two themes
 * (Aincrad Original, light, and Black Swordsman, dark) are built from them in a later step of Foundation's
 * step 5. Album art keeps its own colours: these are for the app's chrome only.
 */
object NerveGearPalette {
    // Aincrad Original (the light theme)
    val OriginalBackground = Color(0xFFF1F3F5)
    val OriginalPanel = Color(0xFFFFFFFF)
    val OriginalText = Color(0xFF343D43)
    val OriginalTextSecondary = Color(0xFF65727A)
    val OriginalBorder = Color(0xFFCDD5DB)

    /** Selection. Never the only sign of it: a selected icon also gets its double ring. */
    val Gold = Color(0xFFEAA600)
    val Charcoal = Color(0xFF484848)
    val Confirm = Color(0xFF287FA8)
    val Cancel = Color(0xFFB72559)

    // Start-up diagnostics. DESIGN.md gives "verde menta" no value: this mint is provisional.
    val DiagnosticCyan = Color(0xFF00A9D7)
    val DiagnosticIce = Color(0xFFA4E9F1)
    val DiagnosticViolet = Color(0xFFA69BD8)
    val DiagnosticMint = Color(0xFF8FE3C6)

    // Black Swordsman (the dark theme); its accents are the gold above and the cyan.
    val SwordsmanBackground = Color(0xFF0B1119)
    val SwordsmanPanel = Color(0xFF19232E)
    val SwordsmanText = Color(0xFFF2F6FA)
}
