package com.stash.data.download.phone

import java.text.Normalizer

/** Where a copy goes: its folder (ends in `/`, from the top of the storage) and its name without an extension. */
data class PhonePlace(val folder: String, val base: String)

/**
 * The folders and names of the copies, as people read them: `Music/Aincrad Music/Artist/Album/Artist - Title.opus`.
 * Android's shared storage takes no slashes, colons, quotes, asterisks, question marks, angle brackets or bars, a leading
 * dot hides the file, and a name has 255 bytes at most.
 */
object PhoneNames {
    /** The app's folder in the phone's Music folder. */
    const val ROOT = "Music/Aincrad Music/"

    /** The playlists' folder in it. */
    const val LISTS = ROOT + "Playlists/"

    /** Room for the extension, a "(2)" and what MediaStore puts before a file it hasn't finished. */
    private const val MAX_BASE_BYTES = 180
    private const val MAX_FOLDER_BYTES = 120

    fun placeOf(title: String, artist: String, albumArtist: String, album: String): PhonePlace {
        val by = clean(artist, MAX_FOLDER_BYTES)
        val folder = listOf(clean(albumArtist, MAX_FOLDER_BYTES).ifEmpty { by }, clean(album, MAX_FOLDER_BYTES))
            .filter { it.isNotEmpty() }
            .joinToString("") { "$it/" }
        val name = clean(title, MAX_BASE_BYTES).ifEmpty { "_" }
        return PhonePlace(ROOT + folder, clean(if (by.isEmpty()) name else "$by - $name", MAX_BASE_BYTES))
    }

    fun placeOfList(name: String): PhonePlace = PhonePlace(LISTS, clean(name, MAX_BASE_BYTES).ifEmpty { "Playlist" })

    /** The lyrics file of the song in [songFile]: players look for the same name with another extension. */
    fun lyricsName(songFile: String): String = songFile.substringBeforeLast('.') + ".lrc"

    /** [file] was named after [base]: just it, or numbered because another file had the name. */
    fun isNamedAfter(file: String, base: String): Boolean {
        val name = file.substringBeforeLast('.')
        return name.equals(base, ignoreCase = true) ||
            (name.startsWith("$base (", ignoreCase = true) && name.endsWith(')') && name.substring(base.length + 2, name.length - 1).toIntOrNull() != null)
    }

    /** The [n]th song that would have this name: `Artist - Title.opus`, `Artist - Title (2).opus`... */
    fun fileName(base: String, ext: String, n: Int): String = if (n <= 1) "$base.$ext" else "$base ($n).$ext"

    /** The extension of a download's file, from its path or document id, or else from the library's note of its format. */
    fun extensionOf(filePath: String, fileFormat: String): String =
        filePath.substringAfterLast('/').substringAfterLast("%2F").substringAfterLast('.', "")
            .lowercase().takeIf { it.length in 2..5 && it.all { c -> c in 'a'..'z' || c in '0'..'9' } }
            ?: fileFormat.lowercase().ifBlank { "m4a" }

    /** [text] as a file or folder name of at most [maxBytes] bytes; empty when nothing of it can be used. */
    fun clean(text: String, maxBytes: Int): String {
        val kept = StringBuilder()
        for (c in Normalizer.normalize(text, Normalizer.Form.NFC)) {
            when {
                c in "/\\:|" -> kept.append('-')
                c == '"' -> kept.append('\'')
                c in "*?<>" -> Unit
                c.isISOControl() || c.isWhitespace() -> kept.append(' ')
                else -> kept.append(c)
            }
        }
        val readable = kept.toString().replace(SPACES, " ").trimStart(' ', '.').trimEnd(' ', '.')
        return cut(readable, maxBytes).trimEnd(' ', '.')
    }

    /** The longest start of [text] that fits, never half a character. */
    private fun cut(text: String, maxBytes: Int): String {
        var bytes = 0
        var end = 0
        while (end < text.length) {
            val point = text.codePointAt(end)
            bytes += when {
                point < 0x80 -> 1
                point < 0x800 -> 2
                point < 0x10000 -> 3
                else -> 4
            }
            if (bytes > maxBytes) break
            end += Character.charCount(point)
        }
        return text.substring(0, end)
    }

    private val SPACES = Regex(" {2,}")
}
