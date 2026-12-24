package com.stash.core.data.playlistfile

/**
 * A playlist as a `.m3u8` other players read ([M3uPlaylist] reads it back): UTF-8, each song's length and name before its
 * file. The files are given relative to the playlist's own folder, so the list still works on an SD card or a computer.
 */
object M3uWriter {
    /** A song of the list. [path] is its file, as [relativePath] gives it. */
    data class Song(val title: String, val artist: String, val durationMs: Long, val path: String)

    fun write(name: String, songs: List<Song>): String = buildString {
        append("#EXTM3U\n")
        append("#PLAYLIST:").append(line(name)).append('\n')
        for (song in songs) {
            // -1 is the format's "length unknown".
            val seconds = if (song.durationMs > 0) (song.durationMs + 500) / 1000 else -1
            append("#EXTINF:").append(seconds).append(',').append(line(song.artist)).append(" - ").append(line(song.title)).append('\n')
            append(song.path).append('\n')
        }
    }

    /** [file] in [folder], as seen from [from]. Both folders count from the same top: `Music/App/Playlists/`. */
    fun relativePath(from: String, folder: String, file: String): String {
        val here = from.split('/').filter { it.isNotEmpty() }
        val there = folder.split('/').filter { it.isNotEmpty() }
        val shared = here.zip(there).takeWhile { (a, b) -> a.equals(b, ignoreCase = true) }.size
        return (List(here.size - shared) { ".." } + there.drop(shared) + file).joinToString("/")
    }

    /** A line break in a name would end the entry there. */
    private fun line(text: String): String = text.replace(BREAKS, " ").trim()

    private val BREAKS = Regex("[\\r\\n]+")
}
