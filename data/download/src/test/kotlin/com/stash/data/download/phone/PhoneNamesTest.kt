package com.stash.data.download.phone

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** [PhoneNames]: folders and names people can read, that Android's shared storage takes as they are. */
class PhoneNamesTest {

    private fun place(title: String, artist: String = "Artist", albumArtist: String = "", album: String = "Album") =
        PhoneNames.placeOf(title, artist, albumArtist, album)

    @Test fun `a song goes under its artist and album, named after both`() {
        assertThat(place("Canción", artist = "Café Tacvba", album = "Re"))
            .isEqualTo(PhonePlace("Music/Aincrad Music/Café Tacvba/Re/", "Café Tacvba - Canción"))
        // An album of several artists stays in one folder.
        assertThat(place("Song", artist = "A feat. B", albumArtist = "Various Artists").folder)
            .isEqualTo("Music/Aincrad Music/Various Artists/Album/")
        assertThat(place("Song", album = "").folder).isEqualTo("Music/Aincrad Music/Artist/")
        assertThat(place("Song", artist = "", album = "")).isEqualTo(PhonePlace("Music/Aincrad Music/", "Song"))
    }

    @Test fun `what a file name can't have is replaced or left out`() {
        assertThat(place("AC/DC: \"Live\" <1/2>?*|\\", artist = "X").base).isEqualTo("X - AC-DC- 'Live' 1-2--")
        assertThat(place("Tab\tand\nline").base).isEqualTo("Artist - Tab and line")
        // A leading dot hides a folder; dots and spaces at the end are lost on the way to a computer.
        assertThat(place("Song", artist = "...And You", album = "Etc... ").folder).isEqualTo("Music/Aincrad Music/And You/Etc/")
        assertThat(place("???", artist = "///").base).isEqualTo("--- - _")
        assertThat(place("???", artist = "...", album = "..")).isEqualTo(PhonePlace("Music/Aincrad Music/", "_"))
    }

    @Test fun `a folder can't be led out of`() {
        val folder = place("Song", artist = "../../DCIM", album = "..").folder
        assertThat(folder).isEqualTo("Music/Aincrad Music/-..-DCIM/")
        assertThat(folder.split('/')).doesNotContain("..")
    }

    @Test fun `every alphabet is kept, and long names are cut between characters`() {
        assertThat(place("夜に駆ける", artist = "YOASOBI").base).isEqualTo("YOASOBI - 夜に駆ける")
        // An accent written as its own character becomes the usual one letter: the same name every time.
        assertThat(place("Cancio\u0301n").base).isEqualTo("Artist - Canci\u00f3n")
        for (text in listOf("a", "é", "夜", "\uD83C\uDFB5")) {
            val base = place(text.repeat(400), artist = "").base
            assertThat(base.toByteArray().size).isAtMost(180)
            assertThat(base.toByteArray().size).isAtLeast(176)
            assertThat(base).isEqualTo(text.repeat(base.length / text.length))
        }
    }

    @Test fun `the second song of a name is numbered`() {
        assertThat(PhoneNames.fileName("A - B", "opus", 1)).isEqualTo("A - B.opus")
        assertThat(PhoneNames.fileName("A - B", "opus", 2)).isEqualTo("A - B (2).opus")
    }

    @Test fun `a playlist's file has its name, and lyrics their song's`() {
        assertThat(PhoneNames.placeOfList("De viaje / 2024")).isEqualTo(PhonePlace("Music/Aincrad Music/Playlists/", PhoneNames.placeOfList("De viaje / 2024").base))
        assertThat(PhoneNames.placeOfList("De viaje / 2024").base).doesNotContain("/")
        assertThat(PhoneNames.placeOfList(" . ").base).isEqualTo("Playlist")
        assertThat(PhoneNames.lyricsName("A - Mr. B (2).opus")).isEqualTo("A - Mr. B (2).lrc")
    }

    @Test fun `a numbered file is still named after its playlist, another playlist's isn't`() {
        assertThat(PhoneNames.isNamedAfter("Mix.m3u8", "Mix")).isTrue()
        assertThat(PhoneNames.isNamedAfter("Mix (2).m3u8", "mix")).isTrue()
        assertThat(PhoneNames.isNamedAfter("Mix (live).m3u8", "Mix")).isFalse()
        assertThat(PhoneNames.isNamedAfter("Mix (2).m3u8", "Mix (2)")).isTrue()
        assertThat(PhoneNames.isNamedAfter("Mixes.m3u8", "Mix")).isFalse()
        assertThat(PhoneNames.isNamedAfter("Mix (.m3u8", "Mix")).isFalse()
    }

    @Test fun `the extension is the file's own, wherever it is`() {
        assertThat(PhoneNames.extensionOf("/data/user/0/app/files/music/a b.FLAC", "opus")).isEqualTo("flac")
        assertThat(PhoneNames.extensionOf("content://x/tree/primary%3AMusic/document/primary%3AMusic%2Fv1.2%2Fsong.m4a", "opus")).isEqualTo("m4a")
        assertThat(PhoneNames.extensionOf("content://x/document/msf%3A12", "OPUS")).isEqualTo("opus")
        assertThat(PhoneNames.extensionOf("/music/Mr. Brightside", "mp3")).isEqualTo("mp3")
        assertThat(PhoneNames.extensionOf("/music/song", "")).isEqualTo("m4a")
    }
}
