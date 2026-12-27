package com.stash.feature.nowplaying

import android.content.res.Resources
import com.stash.core.model.Track
import com.stash.core.ui.util.UiText
import com.stash.core.ui.util.uiText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The player's texts built from pieces, as the screen writes them in each language. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerTextTest {

    private val res: Resources get() = RuntimeEnvironment.getApplication().resources

    private fun UiText.read() = resolve(res)

    private val lyricsAdded = uiText(R.string.np_msg_words_added)

    @Test fun `the Up next line shows title and artist, or the title alone`() {
        assertEquals("Two — Metro Boomin", upNextDetail(res, UpNextPeek.Song("Two", "Metro Boomin")))
        assertEquals("Two", upNextDetail(res, UpNextPeek.Song("Two", "")))
        assertEquals("Repeating this song", upNextDetail(res, UpNextPeek.SameSongAgain))
    }

    @Test fun `a message about the lyrics is a sentence, and names the song once another one plays`() {
        assertEquals("Word-synced lyrics added.", uiText(R.string.np_msg_lyrics_sentence, lyricsAdded).read())
        assertEquals(
            "Word-synced lyrics added for 'Song A'.",
            uiText(R.string.np_msg_lyrics_sentence_for, lyricsAdded, "Song A").read(),
        )
    }

    @Test fun `a title with a percent sign is only a title`() {
        assertEquals("Couldn't download '100% Pure'.", uiText(R.string.np_msg_download_failed, "100% Pure").read())
    }

    @Test @Config(qualifiers = "es-rES") fun `the same texts in Spanish`() {
        assertEquals("Se repite esta canción", upNextDetail(res, UpNextPeek.SameSongAgain))
        assertEquals("Letra sincronizada por palabra añadida.", uiText(R.string.np_msg_lyrics_sentence, lyricsAdded).read())
        assertEquals(
            "Letra sincronizada por palabra añadida («Song A»).",
            uiText(R.string.np_msg_lyrics_sentence_for, lyricsAdded, "Song A").read(),
        )
        assertEquals(
            "OPUS · 160 kbps · vía YT",
            trackQualityText(res, Track(id = 1, title = "t", artist = "a", fileFormat = "opus", qualityKbps = 160, streamOrigin = "youtube")),
        )
    }

    @Test @Config(qualifiers = "es-rMX") fun `Latin American Spanish reads the same file`() {
        assertEquals("Cola", res.getString(R.string.np_action_queue))
        assertEquals("Temporizador de sueño", res.getString(titleChoiceLabel(com.stash.core.data.prefs.TitleButton.SLEEP_TIMER)))
    }
}
