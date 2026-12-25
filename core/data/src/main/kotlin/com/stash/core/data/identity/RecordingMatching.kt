package com.stash.core.data.identity

import com.stash.core.common.TrackCanonical
import com.stash.core.common.primaryArtist
import com.stash.core.data.recs.ArtistKey
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs

/** What the library knows of a song that can tell it apart on MusicBrainz. */
data class SongFacts(
    val title: String,
    val artist: String,
    val album: String,
    /** 0 when unknown. */
    val durationMs: Long,
    val isrc: String?,
)

/** An artist in a MusicBrainz credit: [credited] is the name on the record, [name] the artist's own. */
data class MbArtist(val id: String, val name: String, val credited: String, val disambiguation: String)

/** A release a recording is on. */
data class MbRelease(val id: String, val title: String, val groupId: String?, val primaryType: String?, val secondaryTypes: Set<String>, val status: String?)

/** One recording as MusicBrainz lists it. */
data class MbRecording(
    val id: String,
    val title: String,
    /** "live, 1991-10-31: Paramount Theatre": MusicBrainz names a version here, not in the title. */
    val disambiguation: String,
    val artists: List<MbArtist>,
    /** The whole credit as printed: "Queen & David Bowie". */
    val credit: String,
    val lengthMs: Long?,
    val releases: List<MbRelease>,
)

/** Which recording a song is. */
sealed interface Match {
    /**
     * Sure enough to use. [artist] is the one the song is filed under, null when MusicBrainz writes its name another way
     * and the song is known by its ISRC and title. [release] is the album the song came from, when it can be told.
     */
    data class Certain(val recording: MbRecording, val artist: MbArtist?, val release: MbRelease?, val confidence: Int) : Match

    /** Only the listener can tell: the likeliest first, at most [MAX_DOUBTS]. Used for nothing until they do. */
    data class Doubtful(val candidates: List<MbRecording>) : Match

    /** Nothing on MusicBrainz is this song. */
    data object None : Match

    companion object {
        const val MAX_DOUBTS = 3
    }
}

/**
 * Which MusicBrainz recording a song of the library is. Pure: the asking is [IdentityResolver]'s.
 *
 * A name alone never decides. There are many artists called Nirvana, and many songs called "Home": what tells them apart
 * is a code (the ISRC) or the song itself, its length and the album it is on. When those don't settle it the answer is
 * [Match.Doubtful], and the listener decides.
 */
object RecordingMatching {

    /** Lengths this close are one recording: catalogues round, and players count the silence at the end differently. */
    internal const val SAME_LENGTH_MS = 5_000L

    /** Beyond this the lengths speak of another recording, not of a doubt. */
    internal const val DOUBT_LENGTH_MS = 20_000L

    const val SURE = 100
    const val STRONG = 90
    const val GOOD = 80

    /**
     * The match among the recordings MusicBrainz files under the song's own ISRC. Codes are sometimes given to the wrong
     * song, so the title or the artist has to agree too. Null when it files none: the words are tried instead.
     */
    fun byIsrc(song: SongFacts, recordings: List<MbRecording>): Match? {
        if (recordings.isEmpty()) return null
        val byArtist = recordings.filter { creditedTo(song, it) != null }
        val both = byArtist.filter { sameTake(song, it) }
        // Another alphabet or a translated title: the code and the artist settle it, unless the length says it is another
        // take, such as a concert filed under the studio recording's code.
        val nearLength = byArtist.filter { (lengthGap(song, it) ?: 0L) <= DOUBT_LENGTH_MS }
        for ((candidates, confidence) in listOf(both to SURE, nearLength to STRONG)) {
            if (candidates.isNotEmpty() && oneArtist(song, candidates)) return certain(song, candidates, confidence)
        }
        if (byArtist.isNotEmpty()) return doubtful(song, byArtist)
        // An artist written another way ("坂本龍一", "Ryuichi Sakamoto"): the code, the title and the length settle it.
        val byTitle = recordings.filter { sameTake(song, it) }
        val sameLength = byTitle.filter { lengthGap(song, it)?.let { gap -> gap <= SAME_LENGTH_MS } == true }
        if (sameLength.isNotEmpty()) return certain(song, sameLength, GOOD)
        return Match.Doubtful(byTitle.ifEmpty { recordings }.take(Match.MAX_DOUBTS))
    }

    /** The match among the recordings a search by title and artist gives. */
    fun byWords(song: SongFacts, recordings: List<MbRecording>): Match {
        val named = recordings.filter { creditedTo(song, it) != null && sameTake(song, it) }
        if (named.isEmpty()) return Match.None

        val fits = named.filter { recording ->
            val gap = lengthGap(song, recording)
            if (gap == null) albumOf(song, recording) != null else gap <= SAME_LENGTH_MS
        }
        val onAlbum = fits.filter { albumOf(song, it) != null }
        for ((candidates, confidence) in listOf(onAlbum to STRONG, fits to GOOD)) {
            // Two artists of one name both with this song at this length: the album tells, or nobody but the listener does.
            if (candidates.isNotEmpty() && oneArtist(song, candidates)) return certain(song, candidates, confidence)
        }
        val doubts = fits.ifEmpty { named.filter { (lengthGap(song, it) ?: 0L) <= DOUBT_LENGTH_MS } }
        if (doubts.isEmpty()) return Match.None
        return doubtful(song, doubts)
    }

    /** One recording of each artist in [recordings], all credited to the song's name. */
    private fun doubtful(song: SongFacts, recordings: List<MbRecording>) =
        Match.Doubtful(ranked(song, recordings).distinctBy { creditedTo(song, it)?.id }.take(Match.MAX_DOUBTS))

    /** The artist in [recording]'s credit that the song is filed under, or null when none of them is. */
    fun creditedTo(song: SongFacts, recording: MbRecording): MbArtist? {
        val key = ArtistKey.of(leadName(song.artist))
        if (key.isEmpty()) return null
        return recording.artists.firstOrNull { ArtistKey.of(it.credited) == key || ArtistKey.of(it.name) == key }
            // "Queen & David Bowie" may be two artists or a band's name: MusicBrainz says which.
            ?: recording.artists.firstOrNull()?.takeIf { ArtistKey.of(recording.credit) == key }
    }

    /** The first name of a credit, without its guests: "Drake" of "Drake feat. 21 Savage". */
    fun leadName(artist: String): String {
        val first = artist.primaryArtist()
        return GUESTS.replace(first, "").trim().ifEmpty { first }
    }

    private fun certain(song: SongFacts, recordings: List<MbRecording>, confidence: Int): Match.Certain {
        val best = ranked(song, recordings).first()
        return Match.Certain(best, creditedTo(song, best), albumOf(song, best), confidence)
    }

    private fun oneArtist(song: SongFacts, recordings: List<MbRecording>): Boolean =
        recordings.mapNotNull { creditedTo(song, it)?.id }.distinct().size == 1

    /** The one on the song's album first, then the closest in length, then one that is on a proper album. MusicBrainz's order breaks ties. */
    private fun ranked(song: SongFacts, recordings: List<MbRecording>): List<MbRecording> = recordings.sortedWith(
        compareByDescending<MbRecording> { albumOf(song, it) != null }
            .thenBy { lengthGap(song, it) ?: Long.MAX_VALUE }
            .thenByDescending { r -> r.releases.any { it.primaryType == ALBUM && it.secondaryTypes.isEmpty() } },
    )

    /** Same title and same take: "Song" and "Song (Live)" are two, and so are "Song" and one MusicBrainz marks "live". */
    private fun sameTake(song: SongFacts, recording: MbRecording): Boolean {
        if (TrackCanonical.version(song.title).base.isEmpty()) return false // "(Intro)" names no song
        val note = recording.disambiguation.replace(BRACKETS, " ").trim()
        return TrackCanonical.sameTake(song.title, if (note.isEmpty()) recording.title else "${recording.title} ($note)")
    }

    /** How far apart the two lengths are, or null when either is unknown. */
    private fun lengthGap(song: SongFacts, recording: MbRecording): Long? {
        val theirs = recording.lengthMs ?: return null
        return if (song.durationMs > 0L && theirs > 0L) abs(song.durationMs - theirs) else null
    }

    /** The release of the song's album in [recording]'s list: an official one before a bootleg. */
    fun albumOf(song: SongFacts, recording: MbRecording): MbRelease? {
        // Without "(Deluxe Edition)" or " - Single", which stores add and MusicBrainz doesn't.
        val album = TrackCanonical.version(song.album).base
        if (album.isEmpty()) return null
        return recording.releases.filter { TrackCanonical.version(it.title).base == album }
            .minByOrNull { if (it.status == OFFICIAL) 0 else 1 }
    }

    /** The recordings in a MusicBrainz answer: a search's or an ISRC's, which list them the same way. */
    fun recordings(answer: JsonObject): List<MbRecording> =
        answer.list("recordings").mapNotNull { (it as? JsonObject)?.let(::recording) }

    fun recording(o: JsonObject): MbRecording? {
        return MbRecording(
            id = o.text("id") ?: return null,
            title = o.text("title").orEmpty(),
            disambiguation = o.text("disambiguation").orEmpty(),
            artists = o.list("artist-credit").mapNotNull(::artist),
            credit = o.list("artist-credit").joinToString("") { el ->
                val part = el as? JsonObject
                val name = part?.text("name") ?: (part?.get("artist") as? JsonObject)?.text("name")
                name.orEmpty() + (part?.get("joinphrase") as? JsonPrimitive)?.contentOrNull.orEmpty()
            },
            lengthMs = (o["length"] as? JsonPrimitive)?.longOrNull,
            releases = o.list("releases").mapNotNull(::release),
        )
    }

    private fun artist(el: JsonElement): MbArtist? {
        val credit = el as? JsonObject ?: return null
        val artist = credit["artist"] as? JsonObject ?: return null
        val name = artist.text("name") ?: return null
        return MbArtist(
            id = artist.text("id") ?: return null,
            name = name,
            credited = credit.text("name") ?: name,
            disambiguation = artist.text("disambiguation").orEmpty(),
        )
    }

    private fun release(el: JsonElement): MbRelease? {
        val o = el as? JsonObject ?: return null
        val group = o["release-group"] as? JsonObject
        return MbRelease(
            id = o.text("id") ?: return null,
            title = o.text("title").orEmpty(),
            groupId = group?.text("id"),
            primaryType = group?.text("primary-type"),
            secondaryTypes = group?.list("secondary-types").orEmpty().mapNotNullTo(HashSet()) { (it as? JsonPrimitive)?.contentOrNull },
            status = o.text("status"),
        )
    }

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.list(name: String): List<JsonElement> = (this[name] as? JsonArray).orEmpty()

    private val GUESTS = Regex("""\s*[(\[]?\s*\b(?:feat|ft|featuring)\b\.?\s.*$""", RegexOption.IGNORE_CASE)
    private val BRACKETS = Regex("[()\\[\\]]")
    private const val ALBUM = "Album"
    private const val OFFICIAL = "Official"
}
