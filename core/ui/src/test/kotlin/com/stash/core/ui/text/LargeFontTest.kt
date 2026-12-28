package com.stash.core.ui.text

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.stash.core.model.Track
import com.stash.core.ui.ambient.Ground
import com.stash.core.ui.ambient.brandRoles
import com.stash.core.ui.components.AlbumSquareCard
import com.stash.core.ui.components.DiscoverHeroFrame
import com.stash.core.ui.components.DiscoverHeroHeight
import com.stash.core.ui.components.DiscoverHeroText
import com.stash.core.ui.components.TrackOptionsSheet
import com.stash.core.ui.nervegear.NerveGearMenuButton
import com.stash.core.ui.selection.SelectionAction
import com.stash.core.ui.selection.SelectionBottomBar
import com.stash.core.ui.selection.SelectionTopBar
import com.stash.core.ui.theme.StashTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The shared pieces on a small phone, in Spanish, up to the largest font a phone offers: their words stay whole and
 * everything can be reached. The font grows on Android's own curve, on which big texts grow less than small ones.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rES-w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LargeFontTest {

    @get:Rule
    val rule = createComposeRule()

    private var font by mutableStateOf(1f)

    private fun show(content: @Composable () -> Unit) = rule.setContent {
        StashTheme {
            CompositionLocalProvider(LocalDensity provides Density(PX_PER_DP, font)) {
                Box(Modifier.size(360.dp, 640.dp)) { content() }
            }
        }
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    /** Where [text] is laid out, whether or not something above it clips it. */
    private fun boxOf(text: String): Rect {
        val node = rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        return Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))
    }

    private fun assertWhole(text: String) {
        val layout = layoutOf(text)
        assertFalse("«$text» ends in … at $font", layout.isLineEllipsized(layout.lineCount - 1))
        assertFalse("«$text» is split at $font", splitsAWord(text, (0 until layout.lineCount - 1).map { layout.getLineEnd(it) }))
        val seen = rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val laid = boxOf(text)
        assertTrue("«$text» is clipped at $font: $seen of $laid", abs(seen.width - laid.width) <= 1f && abs(seen.height - laid.height) <= 1f)
    }

    /** The size [text] is drawn at, in dp (the small sizes these labels have grow as much as the font says). */
    private fun drawnSize(text: String): Float = layoutOf(text).layoutInput.style.fontSize.value * font

    @Test fun `the menu's names stay whole, and never smaller than at the normal font`() {
        show {
            Row(Modifier.fillMaxWidth()) {
                MENU.forEach { name ->
                    NerveGearMenuButton(Icons.Default.Home, name, selected = name == "Biblioteca", onClick = {}, modifier = Modifier.weight(1f))
                }
            }
        }
        rule.waitForIdle()
        val normal = MENU.associateWith(::drawnSize)
        for (size in FONTS) {
            font = size
            rule.waitForIdle()
            for (name in MENU) {
                assertWhole(name)
                assertTrue("«$name» shrank at $size", drawnSize(name) >= normal.getValue(name) - 0.01f)
            }
        }
        assertTrue("a short name grows", drawnSize("Perfil") > normal.getValue("Perfil") * 1.2f)
    }

    @Test fun `the batch actions keep whole labels, all of them on the screen`() {
        val actions = listOf("Añadir a la cola", "Añadir a playlist", "Quitar la descarga", "Eliminar", "Reproducir a continuación")
        show { SelectionBottomBar(actions.map { SelectionAction(it, it, Icons.Default.Home) {} }) }
        for (size in FONTS) {
            font = size
            rule.waitForIdle()
            // The fifth waits in the ⋮ menu
            for (label in actions.take(4) + "Más") {
                assertWhole(label)
                val box = boxOf(label)
                assertTrue("«$label» is off the screen at $size: $box", box.left >= 0f && box.right <= 360 * PX_PER_DP)
            }
        }
    }

    @Test fun `Select all goes under the count when both don't fit`() {
        show { SelectionTopBar(count = 12, onClose = {}, onSelectAll = {}) }
        val count = "12 seleccionadas"
        val all = "Seleccionar todo"
        rule.waitForIdle()
        assertTrue("side by side at the normal font", abs(boxOf(count).center.y - boxOf(all).center.y) <= 2 * PX_PER_DP)
        for (size in FONTS) {
            font = size
            rule.waitForIdle()
            assertWhole(count)
            assertWhole(all)
        }
        assertTrue("one under the other at the largest", boxOf(all).top >= boxOf(count).bottom)
    }

    @Test fun `the last option of a song's menu can be reached`() {
        font = 2f
        show {
            TrackOptionsSheet(
                track = Track(title = "Teardrop", artist = "Massive Attack", durationMs = 330_000, isDownloaded = true),
                onPlayNext = {},
                onSaveToPlaylist = {},
                onDismiss = {},
                onAddToQueue = {},
                onStartRadio = {},
                onShare = {},
                onViewAlbum = {},
                onDownload = {},
                onRemoveDownload = {},
                onDelete = {},
            )
        }
        rule.onNodeWithText("Eliminar").performScrollTo().assertIsDisplayed()
    }

    @Test fun `a dialog's text scrolls to its end`() {
        font = 2f
        val text = scrollingText {
            Text("Una explicación larga. ".repeat(60))
            Text("El final")
        }
        show { Box(Modifier.heightIn(max = 200.dp)) { text() } }
        rule.onNodeWithText("El final").performScrollTo().assertIsDisplayed()
    }

    @Test fun `a short button keeps its height at the normal font and grows past it`() {
        show { Box(Modifier.testTag("button").heightForFont(34.dp).width(80.dp)) { Spacer(Modifier.height(60.dp)) } }
        assertEquals(34f, heightOf("button"), 0.5f)
        font = 2f
        assertEquals(60f, heightOf("button"), 0.5f)
    }

    @Test fun `a row's cards keep one height, with a line more at a large font`() {
        val long = "Atlantic Jazz Legends: The Complete Sessions"
        show {
            Row {
                AlbumSquareCard(title = long, artist = "Queens Of The Stone Age", thumbnailUrl = null, year = "2026", modifier = Modifier.testTag("long"), onClick = {})
                AlbumSquareCard(title = "Jazz", artist = "Miles", thumbnailUrl = null, year = null, modifier = Modifier.testTag("short"), onClick = {})
            }
        }
        rule.waitForIdle()
        assertEquals(1, layoutOf(long).lineCount)
        assertEquals(heightOf("short"), heightOf("long"), 1f)
        font = 2f
        rule.waitForIdle()
        assertEquals(2, layoutOf(long).lineCount)
        assertEquals(heightOf("short"), heightOf("long"), 1f)
    }

    @Test fun `the hero grows with its words instead of cutting them`() {
        val words = listOf("Actualizado cada día", "Tu descubrimiento diario", "Canciones nuevas para ti")
        show {
            Column {
                DiscoverHeroFrame(roles = brandRoles(Ground.DARK), backdrop = null, modifier = Modifier.testTag("hero")) { roles ->
                    DiscoverHeroText(eyebrow = words[0], title = words[1], body = words[2], roles = roles, modifier = Modifier.weight(1f))
                }
            }
        }
        rule.waitForIdle()
        assertEquals(DiscoverHeroHeight.value, heightOf("hero"), 0.5f)
        font = 2f
        rule.waitForIdle()
        assertTrue("taller at the largest font", heightOf("hero") > DiscoverHeroHeight.value)
        words.forEach(::assertWhole)
    }

    /** In dp. */
    private fun heightOf(tag: String): Float = rule.onNodeWithTag(tag).fetchSemanticsNode().size.height / PX_PER_DP

    private companion object {
        /** xxhdpi, as the qualifiers say. */
        const val PX_PER_DP = 3f
        val FONTS = listOf(1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f)
        val MENU = listOf("Perfil", "Biblioteca", "Explorar", "Sonido", "Grupo", "Sistema")
    }
}
