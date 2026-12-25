package com.stash.core.data.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingMatchingTest {

    private val nirvanaUs = MbArtist("us", "Nirvana", "Nirvana", "1980s-1990s US grunge band")
    private val nirvanaUk = MbArtist("uk", "Nirvana", "Nirvana", "60s band from the UK")

    private fun song(
        title: String = "Lithium",
        artist: String = "Nirvana",
        album: String = "",
        durationMs: Long = 257_000,
        isrc: String? = null,
    ) = SongFacts(title, artist, album, durationMs, isrc)

    private fun recording(
        id: String,
        artist: MbArtist = nirvanaUs,
        title: String = "Lithium",
        lengthMs: Long? = 257_000,
        note: String = "",
        releases: List<MbRelease> = emptyList(),
    ) = MbRecording(id, title, note, listOf(artist), artist.credited, lengthMs, releases)

    private fun album(title: String, id: String = title, status: String? = "Official") =
        MbRelease(id, title, "group-$title", "Album", emptySet(), status)

    private fun certain(match: Match?): Match.Certain = match as Match.Certain

    @Test fun `two artists of one name are never told apart by the name`() {
        val match = RecordingMatching.byWords(song(), listOf(recording("a", nirvanaUs), recording("b", nirvanaUk)))

        assertEquals(listOf("a", "b"), (match as Match.Doubtful).candidates.map { it.id })
    }

    @Test fun `the length tells them apart`() {
        val match = RecordingMatching.byWords(song(), listOf(recording("b", nirvanaUk, lengthMs = 180_000), recording("a", nirvanaUs)))

        assertEquals("us", certain(match).artist?.id)
        assertEquals(RecordingMatching.GOOD, certain(match).confidence)
    }

    @Test fun `the album tells them apart when the length doesn't`() {
        val match = RecordingMatching.byWords(
            song(album = "Nevermind (Deluxe Edition)"),
            listOf(recording("b", nirvanaUk), recording("a", nirvanaUs, releases = listOf(album("Nevermind")))),
        )

        assertEquals("us", certain(match).artist?.id)
        assertEquals("Nevermind", certain(match).release?.id)
        assertEquals(RecordingMatching.STRONG, certain(match).confidence)
    }

    @Test fun `with neither a length nor an album the name and the title are not enough`() {
        val match = RecordingMatching.byWords(song(durationMs = 0), listOf(recording("a")))

        assertTrue(match is Match.Doubtful)
    }

    @Test fun `another artist's song of the same title is not a match`() {
        val other = MbArtist("x", "Evanescence", "Evanescence", "")

        assertEquals(Match.None, RecordingMatching.byWords(song(), listOf(recording("a", other))))
    }

    @Test fun `a live recording is not the studio one`() {
        val live = recording("live", note = "live, 1991-10-31: Paramount Theatre, Seattle")

        assertEquals(Match.None, RecordingMatching.byWords(song(), listOf(live)))
        assertEquals("live", certain(RecordingMatching.byWords(song(title = "Lithium - Live"), listOf(recording("studio"), live))).recording.id)
    }

    @Test fun `a length far off is another recording and one a little off is a doubt`() {
        assertEquals(Match.None, RecordingMatching.byWords(song(), listOf(recording("a", lengthMs = 400_000))))
        assertTrue(RecordingMatching.byWords(song(), listOf(recording("a", lengthMs = 268_000))) is Match.Doubtful)
    }

    @Test fun `the ISRC settles it when the title and the artist agree`() {
        val match = certain(RecordingMatching.byIsrc(song(title = "Lithium - Remastered 2021"), listOf(recording("a", lengthMs = null))))

        assertEquals("us", match.artist?.id)
        assertEquals(RecordingMatching.SURE, match.confidence)
    }

    @Test fun `an ISRC filed under someone else's song is a doubt`() {
        val wrong = recording("a", MbArtist("x", "Someone", "Someone", ""), title = "Another Song")

        assertTrue(RecordingMatching.byIsrc(song(), listOf(wrong)) is Match.Doubtful)
    }

    @Test fun `a concert under the studio recording's ISRC is a doubt, and a translated title is not`() {
        val studio = listOf(recording("studio"))

        assertTrue(RecordingMatching.byIsrc(song(title = "Lithium (Live)", durationMs = 310_000), studio) is Match.Doubtful)
        assertEquals(RecordingMatching.STRONG, certain(RecordingMatching.byIsrc(song(title = "Litio"), studio)).confidence)
    }

    @Test fun `two artists of one name under one ISRC are a doubt`() {
        val match = RecordingMatching.byIsrc(song(), listOf(recording("a", nirvanaUs), recording("b", nirvanaUk)))

        assertEquals(listOf("a", "b"), (match as Match.Doubtful).candidates.map { it.id })
    }

    @Test fun `an artist written in another alphabet leaves the song certain and its artist unknown`() {
        val sakamoto = MbArtist("s", "坂本龍一", "坂本龍一", "")
        val match = certain(
            RecordingMatching.byIsrc(
                song(title = "Merry Christmas Mr. Lawrence", artist = "Ryuichi Sakamoto", durationMs = 277_000),
                listOf(recording("a", sakamoto, title = "Merry Christmas Mr. Lawrence", lengthMs = 277_500)),
            ),
        )

        assertNull(match.artist)
        assertEquals(RecordingMatching.GOOD, match.confidence)
    }

    @Test fun `an ISRC MusicBrainz doesn't list leaves the song to its words`() {
        assertNull(RecordingMatching.byIsrc(song(), emptyList()))
    }

    @Test fun `of two recordings by one artist the one on the song's album is taken`() {
        val match = certain(
            RecordingMatching.byWords(
                song(album = "Nevermind"),
                listOf(
                    recording("best-of", releases = listOf(album("Nirvana"))),
                    recording("album", lengthMs = 259_000, releases = listOf(album("Nevermind", "bootleg", "Bootleg"), album("Nevermind", "official"))),
                ),
            ),
        )

        assertEquals("album", match.recording.id)
        assertEquals("official", match.release?.id)
    }

    @Test fun `a guest is not the song's artist`() {
        val duet = MbRecording(
            "a", "Under Pressure", "", listOf(MbArtist("q", "Queen", "Queen", ""), MbArtist("b", "David Bowie", "David Bowie", "")),
            "Queen & David Bowie", 248_000, emptyList(),
        )
        fun artistOf(credit: String) =
            certain(RecordingMatching.byWords(song(title = "Under Pressure", artist = credit, durationMs = 248_000), listOf(duet))).artist?.id

        assertEquals("q", artistOf("Queen & David Bowie"))
        assertEquals("q", artistOf("Queen, David Bowie"))
        assertEquals("q", artistOf("Queen feat. David Bowie"))
        assertEquals("b", artistOf("David Bowie"))
    }
}
