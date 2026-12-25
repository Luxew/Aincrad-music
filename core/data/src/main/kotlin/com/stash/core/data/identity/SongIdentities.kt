package com.stash.core.data.identity

import com.stash.core.common.TrackCanonical
import com.stash.core.data.db.dao.DoubtfulSong
import com.stash.core.data.db.dao.SongIdentityDao
import com.stash.core.data.db.dao.SongToIdentify
import com.stash.core.data.db.entity.IdentityHow
import com.stash.core.data.db.entity.IdentityState
import com.stash.core.data.db.entity.SongIdentityEntity
import com.stash.core.data.lastfm.LastFmLookupRules
import com.stash.core.data.recs.ArtistKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** A recording offered to the listener: enough to tell two artists of one name apart, and to file the choice. */
@Serializable
data class IdentityDoubt(
    val recordingId: String,
    val title: String,
    /** "live, 1991": what MusicBrainz says of this recording. */
    val note: String = "",
    val artistId: String? = null,
    val artist: String,
    /** What [artistId] goes under once chosen. */
    val artistKey: String = "",
    /** "90s US grunge band": what MusicBrainz says to tell this artist from others of the name. */
    val artistNote: String = "",
    val album: String? = null,
    val releaseId: String? = null,
    val releaseGroupId: String? = null,
    val lengthMs: Long? = null,
)

/** A song to confirm, with the recordings it might be. */
data class SongDoubt(val song: DoubtfulSong, val doubts: List<IdentityDoubt>)

/** What the library knows of its songs' identities. The asking is [IdentityResolver]'s. */
@Singleton
class SongIdentities @Inject constructor(private val dao: SongIdentityDao) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The MusicBrainz id of the artist called [name] that a page showing [titles] is about: the one whose song or album in
     * this library is on the page too. Null when the library and the page share nothing, since each can have a different
     * artist of that name, and null when they share something with two of them.
     */
    suspend fun artistOnPage(name: String, titles: Collection<String>): String? {
        val shown = titles.mapNotNullTo(HashSet(), ::wordsOf)
        return dao.placedSongs(identityKey(name))
            .filter { wordsOf(it.title) in shown || wordsOf(it.album) in shown }
            .map { it.artistId }.distinct().singleOrNull()
    }

    /** A title as YouTube and the library can agree on it; null when it is blank or only brackets. */
    private fun wordsOf(title: String): String? = TrackCanonical.title(title).takeIf { it.isNotEmpty() }

    /** The row of a song that is settled, or null. */
    suspend fun certain(trackId: Long): SongIdentityEntity? =
        dao.of(trackId)?.takeIf { it.state == IdentityState.CERTAIN.name }

    /** The songs that need the listener, each with what it might be. */
    val toConfirm: Flow<List<SongDoubt>> = dao.observeDoubtful().map { songs ->
        songs.mapNotNull { song -> doubts(song.doubts).takeIf { it.isNotEmpty() }?.let { SongDoubt(song, it) } }
    }

    /** The listener says [trackId] is [recordingId], one of the ones offered. False when it no longer is one of them. */
    suspend fun confirm(trackId: Long, recordingId: String, now: Long = System.currentTimeMillis()): Boolean {
        val row = dao.of(trackId) ?: return false
        val chosen = row.doubts?.let(::doubts)?.firstOrNull { it.recordingId == recordingId } ?: return false
        dao.save(
            listOf(
                row.copy(
                    state = IdentityState.CERTAIN.name,
                    how = IdentityHow.LISTENER.name,
                    confidence = RecordingMatching.SURE,
                    recordingId = chosen.recordingId,
                    artistId = chosen.artistId,
                    artistKey = chosen.artistKey.ifEmpty { row.artistKey },
                    releaseId = chosen.releaseId,
                    releaseGroupId = chosen.releaseGroupId,
                    doubts = null,
                    checkedAt = now,
                ),
            ),
        )
        return true
    }

    /** The listener says [trackId] is none of the ones offered. It isn't asked about again. */
    suspend fun noneOfThese(trackId: Long, now: Long = System.currentTimeMillis()) {
        val row = dao.of(trackId) ?: return
        dao.save(listOf(row.copy(state = IdentityState.NONE.name, how = IdentityHow.LISTENER.name, doubts = null, checkedAt = now)))
    }

    /** Files what MusicBrainz said of these songs. What the listener has decided stays. */
    internal suspend fun file(found: List<Found>, now: Long) {
        found.map { row(it, now) }.chunked(MAX_IDS).forEach { dao.saveFound(it) }
    }

    /** One song's answer: how it was asked, and what came of it. */
    internal data class Found(val song: SongToIdentify, val how: IdentityHow, val match: Match)

    private fun row(found: Found, now: Long): SongIdentityEntity {
        val song = found.song
        val blank = SongIdentityEntity(
            trackId = song.id,
            state = IdentityState.NONE.name,
            how = found.how.name,
            artistKey = identityKey(song.artist),
            askedAs = song.askedAs,
            checkedAt = now,
        )
        return when (val match = found.match) {
            is Match.Certain -> blank.copy(
                state = IdentityState.CERTAIN.name,
                confidence = match.confidence,
                recordingId = match.recording.id,
                artistId = match.artist?.id,
                // Of "Queen & David Bowie" it is Queen's id, so it goes under Queen.
                artistKey = match.artist?.let { keyOf(it, song) } ?: blank.artistKey,
                releaseId = match.release?.id,
                releaseGroupId = match.release?.groupId,
            )
            is Match.Doubtful -> blank.copy(
                state = IdentityState.DOUBTFUL.name,
                doubts = json.encodeToString(match.candidates.map { doubt(song, it) }),
            )
            Match.None -> blank
        }
    }

    /** The key of [artist] as the library writes the name, or as the record does when the library joins two names. */
    private fun keyOf(artist: MbArtist, song: SongToIdentify): String {
        val written = identityKey(song.artist)
        return if (written == ArtistKey.of(artist.name) || written == ArtistKey.of(artist.credited)) written else ArtistKey.of(artist.credited)
    }

    private fun doubt(song: SongToIdentify, recording: MbRecording): IdentityDoubt {
        val facts = song.facts()
        val credited = RecordingMatching.creditedTo(facts, recording)
        val artist = credited ?: recording.artists.firstOrNull()
        val release = RecordingMatching.albumOf(facts, recording)
        return IdentityDoubt(
            recordingId = recording.id,
            title = recording.title,
            note = recording.disambiguation,
            // Someone the song isn't filed under is shown, and never taken for its artist.
            artistId = credited?.id,
            artistKey = credited?.let { keyOf(it, song) }.orEmpty(),
            artist = artist?.credited.orEmpty(),
            artistNote = artist?.disambiguation.orEmpty(),
            album = (release ?: recording.releases.firstOrNull())?.title,
            releaseId = release?.id,
            releaseGroupId = release?.groupId,
            lengthMs = recording.lengthMs,
        )
    }

    private fun doubts(stored: String): List<IdentityDoubt> =
        runCatching { json.decodeFromString<List<IdentityDoubt>>(stored) }.getOrDefault(emptyList())

    private companion object {
        /** Under SQLite's limit of variables in one statement. */
        const val MAX_IDS = 500
    }
}

/** The song as it is asked about: without what YouTube adds, "(Official Video)" on a title and " - Topic" on an artist. */
internal fun SongToIdentify.facts() =
    SongFacts(LastFmLookupRules.cleanTitle(title), LastFmLookupRules.cleanArtist(artist), album, durationMs, isrc)

/** What an artist's songs are filed under: the first name of a credit, in one spelling. */
internal fun identityKey(artist: String): String =
    ArtistKey.of(RecordingMatching.leadName(LastFmLookupRules.cleanArtist(artist)))
