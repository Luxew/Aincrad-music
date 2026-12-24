package com.stash.core.data.playlistfile

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The `.m3u8` of a playlist saved to the phone: what [M3uWriter] writes, [M3uPlaylist] reads back. */
class M3uWriterTest {

    @Test fun `each song has its length, its name and its file, seen from the playlist's folder`() {
        val path = M3uWriter.relativePath("Music/App/Playlists/", "Music/App/Björk/Homogenic/", "Björk - Jóga.opus")
        assertThat(M3uWriter.write("De viaje", listOf(M3uWriter.Song("Jóga", "Björk", 305_400, path)))).isEqualTo(
            """
            #EXTM3U
            #PLAYLIST:De viaje
            #EXTINF:305,Björk - Jóga
            ../Björk/Homogenic/Björk - Jóga.opus

            """.trimIndent(),
        )
    }

    @Test fun `paths go up only as far as the folders differ`() {
        assertThat(M3uWriter.relativePath("Music/App/Playlists/", "Music/App/Playlists/", "a.mp3")).isEqualTo("a.mp3")
        assertThat(M3uWriter.relativePath("Music/App/Playlists/", "Music/App/", "a.mp3")).isEqualTo("../a.mp3")
        assertThat(M3uWriter.relativePath("Music/App/Playlists/", "music/app/X/", "a.mp3")).isEqualTo("../X/a.mp3")
        assertThat(M3uWriter.relativePath("Music/App/Playlists/", "Podcasts/", "a.mp3")).isEqualTo("../../../Podcasts/a.mp3")
    }

    @Test fun `what is written reads back the same`() {
        val songs = listOf(
            M3uWriter.Song("Hello, \"World\"", "AC/DC", 200_000, "../AC-DC/1.mp3"),
            M3uWriter.Song("夜に駆ける", "YOASOBI", 261_000, "../YOASOBI/2.opus"),
            M3uWriter.Song("Two\nlines", "Someone", 0, "../Someone/3.flac"),
        )
        val read = M3uPlaylist.read(M3uWriter.write("My list\r\n#EXTM3U", songs), limit = 100)
        assertThat(read.title).isEqualTo("My list #EXTM3U")
        assertThat(read.songs.map { it.title }).containsExactly("Hello, \"World\"", "夜に駆ける", "Two lines").inOrder()
        assertThat(read.songs.map { it.artist }).containsExactly("AC/DC", "YOASOBI", "Someone").inOrder()
        assertThat(read.songs.map { it.durationMs }).containsExactly(200_000L, 261_000L, null).inOrder()
    }

    @Test fun `a list with no songs is still a list`() {
        assertThat(M3uWriter.write("Empty", emptyList())).isEqualTo("#EXTM3U\n#PLAYLIST:Empty\n")
    }
}
