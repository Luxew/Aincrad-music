package com.stash.core.data.lyrics

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.entity.LyricsEntity
import org.junit.After
import org.junit.Test
import java.util.Locale

class LrcTextTest {
    private val locale = Locale.getDefault()

    @After fun tearDown() = Locale.setDefault(locale)

    private fun lyrics(synced: String? = null, plain: String? = null) = LyricsEntity(
        trackId = 1, plainText = plain, syncedLrc = synced, instrumental = false, language = null, source = "test",
        sourceLyricsId = null, fetchedAt = 1,
    )

    private fun text(lyrics: LyricsEntity, album: String = "Album", albumArtist: String = "", durationMs: Long = 185_000) =
        LrcText.of("Title", "Artist", albumArtist, album, durationMs, lyrics)

    @Test fun `the song's tags come first, then the timed lines`() {
        assertThat(text(lyrics(synced = "[00:01.00]One", plain = "One")).lines()).containsExactly(
            "[ti:Title]", "[ar:Artist]", "[al:Album]", "[length:3:05]", "[by:Aincrad Music]", "[00:01.00]One",
        ).inOrder()
    }

    @Test fun `plain lines when there are no timed ones, and no tag for what isn't known`() {
        assertThat(text(lyrics(synced = " ", plain = "One\nTwo"), album = "", albumArtist = "Band", durationMs = 0).lines())
            .containsExactly("[ti:Title]", "[ar:Band]", "[by:Aincrad Music]", "One", "Two").inOrder()
        assertThat(LrcText.hasWords(lyrics(synced = " ", plain = ""))).isFalse()
        assertThat(LrcText.hasWords(lyrics(plain = "One"))).isTrue()
    }

    @Test fun `the length is in digits a player reads, on any phone`() {
        Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))
        assertThat(text(lyrics(plain = "One"))).contains("[length:3:05]")
    }
}
