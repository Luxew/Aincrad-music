package com.stash.core.ui.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.stash.core.model.Track
import com.stash.core.ui.theme.StashTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A song's menu opens from every screen: its entries, in the phone's language. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackOptionsSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(downloaded: Boolean) = rule.setContent {
        StashTheme {
            TrackOptionsSheet(
                track = Track(title = "Teardrop", artist = "Massive Attack", durationMs = 330_000, isDownloaded = downloaded),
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
    }

    private fun assertShown(vararg entries: String) = entries.forEach { rule.onNodeWithText(it).assertExists() }

    @Test fun `in English, with the words it always had`() {
        show(downloaded = false)
        assertShown("Play Next", "Add to Queue", "Start radio", "Save to Playlist", "Download", "Share", "View Album", "Delete")
        rule.onAllNodesWithText("Remove download").assertCountEquals(0)
    }

    @Test @Config(qualifiers = "es-rES") fun `in Spanish`() {
        show(downloaded = true)
        assertShown(
            "Reproducir a continuación", "Añadir a la cola", "Iniciar radio", "Guardar en playlist", "Quitar la descarga", "Compartir",
            "Ver álbum", "Eliminar",
        )
        rule.onAllNodesWithText("Descargar").assertCountEquals(0)
    }
}
