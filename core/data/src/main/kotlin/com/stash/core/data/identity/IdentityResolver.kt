package com.stash.core.data.identity

import com.stash.core.common.TrackCanonical
import com.stash.core.data.db.dao.SongIdentityDao
import com.stash.core.data.db.dao.SongToIdentify
import com.stash.core.data.db.entity.IdentityHow
import com.stash.core.data.lastfm.LastFmLookupRules
import com.stash.core.data.musicbrainz.MusicBrainzClient
import com.stash.core.data.musicbrainz.escapeLucene
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks MusicBrainz which recordings the library's songs are ([RecordingMatching] decides, [SongIdentities] files).
 *
 * MusicBrainz takes one request a second, so the order matters. Songs with an ISRC go first: [ISRCS_AT_ONCE] fit in one
 * request. The rest take one each, starting with artists none of whose songs has been placed yet, since one song is
 * enough to know its artist.
 *
 * What is sent is a title, an artist, a length and an album. Never what was played, when or how often.
 */
@Singleton
class IdentityResolver @Inject constructor(
    private val musicBrainz: MusicBrainzClient,
    private val dao: SongIdentityDao,
    private val identities: SongIdentities,
) {
    /** Test seam for "now". */
    internal var clock: () -> Long = System::currentTimeMillis

    /** What a run did. [left] when there is more to ask; [unanswered] when it ended because MusicBrainz stopped answering. */
    data class Run(val asked: Int, val left: Boolean, val unanswered: Boolean)

    /**
     * Asks about library songs until there are none left, [mayGoOn] says stop or MusicBrainz doesn't answer. Each answer
     * is filed as it comes, so stopping loses nothing.
     */
    suspend fun identify(mayGoOn: () -> Boolean): Run {
        val due = dao.songsToIdentify(clock() - ASK_AGAIN_MS, SONGS_PER_RUN)
        val (cantAsk, songs) = due.partition { LastFmLookupRules.isUnlookable(it.artist, it.title) }
        // Voice notes and "Unknown Artist" files: nothing to ask, and filed so that they don't fill the next run.
        identities.file(cantAsk.map { SongIdentities.Found(it, IdentityHow.WORDS, Match.None) }, clock())

        var asked = 0
        val withoutCode = ArrayList<SongToIdentify>()
        val coded = songs.mapNotNull { song -> isrc(song.isrc)?.let { it to song } }
        withoutCode += songs.filter { isrc(it.isrc) == null }

        for (batch in coded.chunked(ISRCS_AT_ONCE)) {
            if (!mayGoOn()) return Run(asked, left = true, unanswered = false)
            val filed = byIsrc(batch) ?: return Run(asked, left = true, unanswered = true)
            // MusicBrainz doesn't know every ISRC: those songs are asked about by name.
            withoutCode += batch.map { it.second }.filter { it.id !in filed }
            asked += filed.size
        }

        for (song in newArtistsFirst(withoutCode, dao.knownArtistKeys().toSet())) {
            if (!mayGoOn()) return Run(asked, left = true, unanswered = false)
            val match = byWords(song) ?: return Run(asked, left = true, unanswered = true)
            identities.file(listOf(SongIdentities.Found(song, IdentityHow.WORDS, match)), clock())
            asked++
        }
        return Run(asked, left = due.size == SONGS_PER_RUN, unanswered = false)
    }

    /** Files the songs of [batch] whose ISRC MusicBrainz lists and gives their ids; null when it didn't answer. */
    private suspend fun byIsrc(batch: List<Pair<String, SongToIdentify>>): Set<Long>? {
        val codes = batch.map { it.first }.distinct()
        val answer = musicBrainz.searchRecordings("isrc:(${codes.joinToString(" OR ")})", MAX_RESULTS) ?: return null
        val byCode = recordingsByIsrc(answer)
        val cut = (answer["count"] as? JsonPrimitive)?.intOrNull?.let { it > answer.size("recordings") } == true

        val found = ArrayList<SongIdentities.Found>()
        for ((code, song) in batch) {
            // An answer that was cut short, or that doesn't say whose code is whose, leaves these to be asked one by one.
            val recordings = byCode[code]
                ?: if (cut || (byCode.isEmpty() && answer.size("recordings") > 0)) {
                    RecordingMatching.recordings(musicBrainz.searchRecordingsByIsrc(code) ?: return null)
                } else {
                    emptyList()
                }
            RecordingMatching.byIsrc(song.facts(), recordings)?.let { found += SongIdentities.Found(song, IdentityHow.ISRC, it) }
        }
        identities.file(found, clock())
        return found.mapTo(HashSet()) { it.song.id }
    }

    /** The recordings of an answer under each of their ISRCs. */
    private fun recordingsByIsrc(answer: JsonObject): Map<String, List<MbRecording>> {
        val out = HashMap<String, MutableList<MbRecording>>()
        for (el in (answer["recordings"] as? JsonArray).orEmpty()) {
            val o = el as? JsonObject ?: continue
            val recording = RecordingMatching.recording(o) ?: continue
            for (code in (o["isrcs"] as? JsonArray).orEmpty()) {
                // A plain string today; an object with the code as its id in older answers.
                val text = (code as? JsonPrimitive ?: (code as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull
                isrc(text)?.let { out.getOrPut(it) { ArrayList() } += recording }
            }
        }
        return out
    }

    private suspend fun byWords(song: SongToIdentify): Match? {
        val facts = song.facts()
        val answer = musicBrainz.searchRecordings(query(facts), MAX_RESULTS) ?: return null
        return RecordingMatching.byWords(facts, RecordingMatching.recordings(answer))
    }

    companion object {
        /** Codes in one request: each may be on several recordings, and an answer holds a hundred. */
        internal const val ISRCS_AT_ONCE = 25
        internal const val MAX_RESULTS = 100

        /** Read in one go: about what a run can ask about. */
        internal const val SONGS_PER_RUN = 1_000

        /** MusicBrainz grows every day, but a song it doesn't have today is rarely there tomorrow. */
        internal const val ASK_AGAIN_MS = 90L * 24 * 3_600_000

        private val ISRC = Regex("[A-Z]{2}[A-Z0-9]{3}\\d{7}")

        /** [raw] as a well-formed ISRC, or null: some files carry junk in that tag. */
        internal fun isrc(raw: String?): String? =
            raw?.uppercase()?.filter { it.isLetterOrDigit() }?.takeIf { ISRC.matches(it) }

        /**
         * The search for a song without a code. The title and the artist must be there; its length and album only move the
         * likely ones up, since a hit song has hundreds of live recordings and an answer holds a hundred.
         */
        internal fun query(song: SongFacts): String = buildString {
            append("+recording:\"").append(escapeLucene(TrackCanonical.version(song.title).base)).append('"')
            append(" +artist:\"").append(escapeLucene(RecordingMatching.leadName(song.artist))).append('"')
            if (song.durationMs > 0) {
                append(" dur:[").append((song.durationMs - RecordingMatching.SAME_LENGTH_MS).coerceAtLeast(0))
                append(" TO ").append(song.durationMs + RecordingMatching.SAME_LENGTH_MS).append(']')
            }
            val album = TrackCanonical.version(song.album).base
            if (album.isNotEmpty()) append(" release:\"").append(escapeLucene(album)).append('"')
        }

        /** One song of each artist not [known] yet, then the rest, each part in its own order. */
        internal fun newArtistsFirst(songs: List<SongToIdentify>, known: Set<String>): List<SongToIdentify> {
            val seen = HashSet(known)
            val (first, rest) = songs.partition { seen.add(identityKey(it.artist)) }
            return first + rest
        }

        private fun JsonObject.size(list: String): Int = (this[list] as? JsonArray)?.size ?: 0
    }
}
