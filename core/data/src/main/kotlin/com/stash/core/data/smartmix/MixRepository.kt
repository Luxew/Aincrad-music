package com.stash.core.data.smartmix

import android.util.Log
import com.stash.core.data.db.dao.MixRunDao
import com.stash.core.data.db.dao.MixTasteDao
import com.stash.core.data.db.dao.PlaylistDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.entity.MixRunEntity
import com.stash.core.data.db.entity.MixRunSongEntity
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.prefs.StashMixPreference
import com.stash.core.data.recs.DailyShuffle
import com.stash.core.data.recs.SongKey
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.smartmix.MixTaste.Companion.toRow
import com.stash.core.model.MusicSource
import com.stash.core.model.PlaylistType
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/** A mix as the screens show it. */
data class SmartMix(
    val key: MixKey,
    val playlistId: Long,
    val name: String,
    /** Up to four covers, "|"-joined, as a playlist keeps them. */
    val artUrl: String?,
    val songs: Int,
    val madeAt: Long,
    val params: MixParams,
    /** Whether an earlier making can be gone back to, and whether a later one can. */
    val hasEarlier: Boolean,
    val hasLater: Boolean,
    val hiddenFromHome: Boolean,
)

/** A song a mix's sources named and that can't play here. */
data class MixIdea(val title: String, val artist: String, val reason: MixReason?)

/** What the page of a mix says of its songs. */
data class MixSongs(
    /** Why each song is in it, by its library id. */
    val reasons: Map<Long, MixReason>,
    val ideas: List<MixIdea>,
)

/**
 * The mixes kept on the phone: makes them ([SmartMixBuilder]), keeps what each making had ([MixRunDao]) and puts the one
 * shown in a playlist, so it plays, queues and opens like any other.
 *
 * A making that comes out with too little changes nothing: what was there stays. Making a mix again keeps the one before,
 * and the listener can go back to it.
 *
 * What the listener asks of the mixes ([MixTaste]) is kept here too: what they say no to leaves the mixes there are at
 * once, and asking for less counts from the next making on.
 */
@Singleton
class MixRepository @Inject constructor(
    private val builder: SmartMixBuilder,
    private val runs: MixRunDao,
    private val tasteRows: MixTasteDao,
    private val limits: MixLimits,
    private val playlists: PlaylistDao,
    private val tracks: TrackDao,
    private val music: MusicRepository,
    private val playable: PlayableNow,
    private val enabled: StashMixPreference,
) {
    /** Test seams: the clock, its days, and the dice of a mix made because the listener asked. */
    internal var now: () -> Long = System::currentTimeMillis
    internal var zone: () -> ZoneId = ZoneId::systemDefault
    internal var roll: () -> Long = Random.Default::nextLong

    /** One making at a time: two of one mix would both write its playlist. */
    private val lock = Mutex()

    /** The mixes there are, in the order Home shows them. */
    fun observe(): Flow<List<SmartMix>> = combine(runs.observeRuns(), playlists.observeSmartMixes()) { kept, lists ->
        val byMix = kept.groupBy { it.mix } // the newest first
        lists.mapNotNull { list ->
            val key = MixKey.ofPlaylist(list.sourceId) ?: return@mapNotNull null
            val theirs = byMix[key.toString()].orEmpty()
            val shown = theirs.indexOfFirst { it.shown }.takeIf { it >= 0 } ?: return@mapNotNull null
            SmartMix(
                key = key,
                playlistId = list.id,
                name = list.name,
                artUrl = list.artUrl,
                songs = list.trackCount,
                madeAt = theirs[shown].madeAt,
                params = paramsOf(theirs[shown]),
                hasEarlier = shown < theirs.lastIndex,
                hasLater = shown > 0,
                hiddenFromHome = list.hideFromHome,
            )
        }.sortedWith(compareBy({ it.key.kind }, { it.key.genre }))
    }.distinctUntilChanged()

    /** Why each song of the making shown is in it, and what couldn't be. */
    fun observeSongs(key: MixKey): Flow<MixSongs> = combine(runs.observeShown(key.toString()), tasteRows.observe()) { songs, _ ->
        val barred = limits.read()
        MixSongs(
            reasons = songs.filter { it.chosen }.mapNotNull { s -> s.trackId?.let { id -> reasonOf(s)?.let { id to it } } }.toMap(),
            ideas = songs.filter { it.suggested && !it.isOut(barred) }.map { MixIdea(it.title, it.artist, reasonOf(it)) },
        )
    }.distinctUntilChanged()

    /** What the listener has asked of the mixes, the last first. */
    val tastes: Flow<List<MixTaste>> = tasteRows.observe().map { rows -> rows.mapNotNull { MixTaste.of(it) } }

    /** Keeps what the listener asks, and takes out of the mixes there are what they no longer want. */
    suspend fun say(taste: MixTaste) {
        tasteRows.put(taste.toRow(now()))
        if (taste is MixTaste.NotSong || taste is MixTaste.NotArtist) lock.withLock { takeOut() }
    }

    /** Forgets it: it counts again from the next making on. */
    suspend fun unsay(taste: MixTaste) = taste.toRow(0L).let { tasteRows.delete(it.kind, it.about) }

    private suspend fun takeOut() {
        val barred = limits.read()
        for (list in playlists.smartMixes()) {
            val key = MixKey.ofPlaylist(list.sourceId)?.takeIf { list.isActive } ?: continue
            val songs = runs.runsOf(key.toString()).firstOrNull { it.shown }?.let { runs.songsOf(it.id) }.orEmpty().filter { it.chosen && it.trackId != null }
            val left = songs.filterNot { it.isOut(barred) }
            if (left.size < songs.size) put(key, left.mapNotNull { it.trackId })
        }
    }

    private fun MixRunSongEntity.isOut(barred: Barred): Boolean = barred.has(SongKey.of(artist, title), videoId) || barred.hasArtist(artist)

    /** Makes every mix whose time has come. The number made. */
    suspend fun renewDue(): Int = lock.withLock {
        if (!enabled.current()) return 0
        val onPhone = playable.onPhoneOnly()
        // Without a connection now but usually with one: a mix that exists can wait a little for the better one.
        val waits = onPhone && playable.streams()
        var made = 0
        for (key in listOf(MixKind.WEEKLY, MixKind.DISCOVER, MixKind.MY_TASTE).map { MixKey(it) } + genresNow(onPhone, waits)) {
            val last = runs.runsOf(key.toString()).firstOrNull()?.let { dayOf(it.madeAt) }
            if (!key.kind.isDue(last, today())) continue
            if (waits && last != null && last >= today().minusDays(MAX_WAIT_DAYS)) continue
            if (make(key, DailyShuffle.seed(key.toString(), today()), onPhone)) made++
        }
        made
    }

    /** Makes one again because the listener asked, with other dice. False when there is too little to make it from. */
    suspend fun renew(key: MixKey): Boolean = lock.withLock { make(key, roll(), playable.onPhoneOnly()) }

    /** Goes back to the making before the one shown, or with [later] on to the one after. */
    suspend fun showOther(key: MixKey, later: Boolean = false): Boolean = lock.withLock {
        val kept = runs.runsOf(key.toString())
        val shown = kept.indexOfFirst { it.shown }
        if (shown < 0) return false
        val other = kept.getOrNull(if (later) shown - 1 else shown + 1) ?: return false
        val barred = limits.read()
        val ids = runs.songsOf(other.id).filter { it.chosen && !it.isOut(barred) }.mapNotNull { it.trackId }
        if (ids.isEmpty()) return false
        runs.show(other.mix, other.id)
        put(key, ids)
        true
    }

    /**
     * The listener cleared some history: what was made from it goes, reasons included, and the mixes are made again from
     * what is left. One that no longer can be is taken away.
     */
    suspend fun remakeAll() = lock.withLock {
        val lists = playlists.smartMixes()
        for (list in lists) takeAway(list)
        if (!enabled.current()) return
        for (list in lists) if (list.isActive) MixKey.ofPlaylist(list.sourceId)?.let { make(it, roll(), playable.onPhoneOnly()) }
    }

    /** Takes a mix off the screens with everything that was made of it. Its playlist stays, empty, for when it comes back. */
    private suspend fun takeAway(list: PlaylistEntity) {
        // The playlist first: a song it still holds is one that is still wanted.
        playlists.replaceMixMembership(list.id, emptyList(), list.name, Instant.ofEpochMilli(now()))
        playlists.setActiveById(list.id, false)
        MixKey.ofPlaylist(list.sourceId)?.let { key -> for (run in runs.runsOf(key.toString())) runs.forget(run.id) }
    }

    /**
     * The genres that have a mix now: the ones there are, until one is due; then the ones played most today, and a mix of a
     * genre that no longer is one of them goes.
     */
    private suspend fun genresNow(onPhone: Boolean, waits: Boolean): List<MixKey> {
        val there = playlists.smartMixes().filter { it.isActive }.mapNotNull { l -> MixKey.ofPlaylist(l.sourceId)?.takeIf { it.kind == MixKind.GENRE } }
        val due = there.isEmpty() || there.any { key -> key.kind.isDue(runs.runsOf(key.toString()).firstOrNull()?.let { dayOf(it.madeAt) }, today()) }
        if (!due || (waits && there.isNotEmpty())) return there
        val wanted = builder.genres(onPhone).map { MixKey(MixKind.GENRE, it) }
        if (wanted.isEmpty()) return there
        for (gone in there - wanted.toSet()) playlists.findBySourceId(gone.sourceId)?.let { takeAway(it) }
        return wanted
    }

    private suspend fun make(key: MixKey, dice: Long, onPhone: Boolean): Boolean {
        val mix = builder.make(key, dice, onPhone) ?: return false.also { Log.i(TAG, "$key: too little to make it from") }
        // Once made it is written whole: the worker being stopped must not leave a making its playlist doesn't hold.
        withContext(NonCancellable) { keep(key, mix, dice) }
        return true
    }

    private suspend fun keep(key: MixKey, mix: BuiltMix, dice: Long) {
        val lastRow = tracks.lastId()
        val rows = mix.chosen.map { c -> c.song.track?.id?.takeIf { it > 0 } ?: music.ensureTrackPersisted(c.song.asTrack().copy(id = 0)) }
        val chosen = mix.chosen.zip(rows).distinctBy { it.second }
        // Written for this making or for another one kept: the last of them to be forgotten takes it along.
        val brought = rows.filterTo(HashSet()) { it > lastRow } + runs.broughtAmong(rows)
        val songs = chosen.map { (c, id) -> c.row(trackId = id, chosen = true, brought = id in brought) } +
            mix.spare.map { it.row(trackId = it.song.track?.id, chosen = false, brought = false) } +
            mix.suggested.map { it.row(trackId = null, chosen = false, brought = false).copy(suggested = true) }
        val run = MixRunEntity(mix = key.toString(), madeAt = now(), dice = dice, params = Json.encodeToString(MixParams.serializer(), mix.params), shown = true)
        runs.keep(run, songs.mapIndexed { i, s -> s.copy(position = i) })
        put(key, chosen.map { it.second })
        for (old in runs.runsOf(key.toString()).drop(KEPT)) runs.forget(old.id)
        Log.i(TAG, "$key: ${chosen.size} songs, ${songs.count { it.brought }} new, onPhone=${mix.params.onPhone}")
    }

    private fun MixCandidate.row(trackId: Long?, chosen: Boolean, brought: Boolean) = MixRunSongEntity(
        runId = 0, position = 0, chosen = chosen, trackId = trackId, artist = song.artist, title = song.title, videoId = song.videoId,
        score = score, reason = Json.encodeToString(MixReason.serializer(), reason), brought = brought,
    )

    /** Puts a making in its mix's playlist. */
    private suspend fun put(key: MixKey, trackIds: List<Long>) {
        val at = Instant.ofEpochMilli(now())
        val there = playlists.findBySourceId(key.sourceId)
        val id = if (there != null) {
            playlists.replaceMixMembership(there.id, trackIds, key.name, at)
            if (!there.isActive) playlists.setActiveById(there.id, true)
            there.id
        } else {
            val list = PlaylistEntity(name = key.name, source = MusicSource.BOTH, sourceId = key.sourceId, type = PlaylistType.STASH_MIX, syncEnabled = true)
            playlists.createMixWithMembership(list, trackIds, at)
        }
        playlists.refreshMixCover(id)
    }

    private fun today(): LocalDate = dayOf(now())

    private fun dayOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone()).toLocalDate()

    private companion object {
        const val TAG = "SmartMix"

        /** Makings kept of each mix, the one shown included. */
        const val KEPT = 5

        /** How long a mix whose time has come waits for a connection. */
        const val MAX_WAIT_DAYS = 9L

        val json = Json { ignoreUnknownKeys = true }

        /** Null for a reason this version doesn't know. */
        fun reasonOf(song: MixRunSongEntity): MixReason? = runCatching { json.decodeFromString(MixReason.serializer(), song.reason) }.getOrNull()

        fun paramsOf(run: MixRunEntity): MixParams = runCatching { json.decodeFromString(MixParams.serializer(), run.params) }.getOrDefault(MixParams())
    }
}
