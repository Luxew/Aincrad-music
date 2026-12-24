package com.stash.data.download.phone

import android.content.Context
import android.os.Build
import android.util.Log
import com.stash.core.data.db.LibrarySwaps
import com.stash.core.data.db.dao.CloudDao
import com.stash.core.data.db.dao.PendingPhoneCopy
import com.stash.core.data.db.dao.PhoneCopyCount
import com.stash.core.data.db.dao.PhoneCopyDao
import com.stash.core.data.db.dao.PhonePlaylistKind
import com.stash.core.data.db.dao.PhonePlaylistSong
import com.stash.core.data.db.dao.SavedPhonePlaylist
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.dao.UnsavedPhoneDownloads
import com.stash.core.data.db.entity.PhoneCopyEntity
import com.stash.core.data.db.entity.PhoneCopyWish
import com.stash.core.data.library.findLibraryCopy
import com.stash.core.data.lyrics.LrcText
import com.stash.core.data.playlistfile.M3uWriter
import com.stash.core.data.prefs.PhoneCopyFormat
import com.stash.core.data.prefs.PhoneCopyPreference
import com.stash.core.data.repository.DownloadRequestResult
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.share.SharedMixRepository
import com.stash.core.model.PlaylistType
import com.stash.core.model.Track
import com.stash.core.model.isScannedSong
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext

/** What the copying is doing now. */
data class SaveToPhoneState(
    val running: Boolean = false,
    /** Songs finished in this run, of [total]. */
    val done: Int = 0,
    val total: Int = 0,
    /** Stopped for lack of room: the bytes that have to be freed. Null when there is room. */
    val missingBytes: Long? = null,
)

/** What a "Save to phone" tap did with its songs. */
data class SaveToPhoneResult(
    /** Being copied now. */
    val copying: Int = 0,
    /** Not downloaded yet: they download first and are copied when they land. */
    val downloading: Int = 0,
    /** Couldn't be asked for: no download could be queued. */
    val refused: Int = 0,
) {
    operator fun plus(other: SaveToPhoneResult) =
        SaveToPhoneResult(copying + other.copying, downloading + other.downloading, refused + other.refused)
}

/** Runs [SaveToPhoneCoordinator.run] as background work: WorkManager in the app, a fake in tests. */
interface SaveToPhoneRunner {
    /** Runs it unless it is running, or waiting to be tried again. */
    fun start()

    /** The listener asked: runs it now, even if it was waiting to be tried again. */
    fun startNow()
    fun stop()
}

/**
 * Copies of the listener's songs in `Music/Aincrad Music`, for any other player. The app's downloads stay where they
 * are; a copy is the listener's file, and outlives the song here and the app itself.
 *
 * What is wanted is on `phone_copies` rows and what is still to copy is a query over them ([PhoneCopyDao.PENDING]).
 * [start] watches it, so a song that was asked for before it was downloaded, or a new download with the switch on, is
 * copied however it arrived. Nothing the listener took away comes back on its own: not a copy they deleted (from here or
 * from another app), not a run they stopped.
 *
 * From Android 11 a copy has its lyrics next to it, and a saved playlist its `.m3u8`. Both are checked against the library
 * the same way: lyrics that arrive later are added then, and a list is rewritten when its songs, their order or its name
 * change.
 */
@Singleton
class SaveToPhoneCoordinator internal constructor(
    private val dao: PhoneCopyDao,
    private val tracks: TrackDao,
    private val music: MusicRepository,
    private val preference: PhoneCopyPreference,
    private val source: PhoneSongSource,
    private val runner: SaveToPhoneRunner,
    /** Null on Android 9 and earlier, where the Music folder needs a permission the app doesn't ask for. */
    private val folder: PhoneFolder?,
    private val librarySwaps: () -> Long,
    private val freeBytes: () -> Long?,
    /** Downloads a playlist's missing songs, and those added to it later; how many it queued. */
    private val keepDownloaded: suspend (PhonePlaylistKind) -> Int,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        dao: PhoneCopyDao,
        tracks: TrackDao,
        music: MusicRepository,
        preference: PhoneCopyPreference,
        sharedMixes: SharedMixRepository,
        source: DownloadedSongSource,
        runner: SaveToPhoneScheduler,
    ) : this(
        dao, tracks, music, preference, source, runner,
        folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) PhoneMusicFolder(context.contentResolver) else null,
        librarySwaps = { LibrarySwaps.count(context) },
        freeBytes = ::sharedStorageFreeBytes,
        keepDownloaded = { playlist ->
            when {
                // Its songs are downloads already.
                playlist.type == PlaylistType.DOWNLOADS_MIX -> 0
                // A followed mix has a switch of its own.
                playlist.sourceId.startsWith("share:") -> sharedMixes.setDownload(playlist.id, true)
                else -> music.setPlaylistDownload(playlist.id, true)
            }
        },
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watcher: Job? = null

    /** One song's copy, or its removal, at a time: a song removed while it is being copied is really gone after. */
    private val files = Mutex()
    private val runs = Mutex()

    /** Runs that ended. The watcher looks again after each: one can start and end between two looks at [state]. */
    private val ended = MutableStateFlow(0)

    private val _state = MutableStateFlow(SaveToPhoneState())
    val state: StateFlow<SaveToPhoneState> = _state.asStateFlow()

    /** Whether this phone can have copies at all; the menus and Settings hide the feature otherwise. */
    val available: Boolean get() = folder != null

    val saveNewDownloads: Flow<Boolean> get() = preference.saveNewDownloads
    val saved: Flow<PhoneCopyCount> get() = dao.observeSavedCount()
    val unsavedDownloads: Flow<UnsavedPhoneDownloads> get() = dao.observeUnsavedDownloads()

    /** What the copies made from now on are. */
    val format: Flow<PhoneCopyFormat> get() = preference.format
    val failed: Flow<Int> get() = dao.observeFailedCount()

    fun isSaved(trackId: Long): Flow<Boolean> = dao.observeSaved(trackId)

    /** Every song of the album is on the phone. */
    fun isAlbumSaved(playlistId: Long): Flow<Boolean> = dao.observeAllSaved(playlistId)

    /** The playlist is kept on the phone, its songs there already or on their way. */
    fun isPlaylistSaved(playlistId: Long): Flow<Boolean> = dao.observePlaylistSaved(playlistId)

    // ── What the listener asks for ──────────────────────────────────────

    /** "Save to phone" on [songs]. One that isn't downloaded is downloaded first, and copied when it lands. */
    suspend fun save(songs: List<Track>): SaveToPhoneResult {
        var result = SaveToPhoneResult()
        // Asked for a few at a time: what was already said stays said if the app is closed half way through a long list.
        for (some in songs.filterNot { it.isScannedSong }.distinctBy { it.id }.chunked(ASK_CHUNK)) {
            val wanted = ArrayList<Long>()
            for (song in some) {
                val (id, how) = try {
                    want(song)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // One song must not take the rest of a selection with it.
                    Log.w(TAG, "a song could not be asked for: ${e.javaClass.simpleName}")
                    null to SaveToPhoneResult(refused = 1)
                }
                id?.let(wanted::add)
                result += how
            }
            dao.ask(wanted)
        }
        go()
        return result
    }

    /** The library row whose file becomes [song]'s copy (null when there is none to be had), and what that takes. */
    private suspend fun want(song: Track): Pair<Long?, SaveToPhoneResult> {
        val refused = null to SaveToPhoneResult(refused = 1)
        val id = music.ensureTrackPersisted(song)
        val row = tracks.getById(id) ?: return refused
        if (row.isDownloaded && row.filePath != null) return id to SaveToPhoneResult(copying = 1)
        return when (music.requestDownload(id)) {
            DownloadRequestResult.QUEUED -> id to SaveToPhoneResult(downloading = 1)
            // Another row of the same song has the file: that one is copied.
            DownloadRequestResult.ALREADY_ON_PHONE -> tracks.findLibraryCopy(
                title = row.title,
                artist = row.artist,
                durationMs = row.durationMs,
                youtubeId = row.youtubeId,
                soundCloudId = row.soundCloudId,
                excludeTrackId = row.id,
                explicit = row.explicit,
            )?.let { it.id to SaveToPhoneResult(copying = 1) } ?: refused
            DownloadRequestResult.NOT_QUEUED -> refused
        }
    }

    /** "Save to phone" on an album: its songs, with no list of their own (players group them by album). */
    suspend fun saveAlbum(playlistId: Long): SaveToPhoneResult = save(music.getTracksByPlaylist(playlistId).first())

    /**
     * "Save to phone" on a playlist: its songs and its list, kept up to date from now on. Those that aren't downloaded
     * download first, and so do the ones added later.
     */
    suspend fun savePlaylist(playlistId: Long): SaveToPhoneResult {
        val playlist = dao.playlistKind(playlistId) ?: return SaveToPhoneResult(refused = 1)
        dao.savePlaylist(playlistId, System.currentTimeMillis())
        val copying = dao.countPendingIn(playlistId, preference.saveNewDownloads.first())
        val queued = try {
            keepDownloaded(playlist)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // What is downloaded is copied all the same, and the next sync queues the rest.
            Log.w(TAG, "a playlist's downloads were not queued: ${e.javaClass.simpleName}")
            0
        }
        go()
        return SaveToPhoneResult(copying = copying, downloading = queued)
    }

    /** "Remove from phone": only the copies go; the songs stay in Aincrad. Throws when the phone doesn't answer, nothing removed. */
    suspend fun remove(trackIds: List<Long>) {
        val folder = folder ?: return
        withContext(Dispatchers.IO + NonCancellable) {
            files.withLock { removeCopies(folder, trackIds) }
        }
    }

    suspend fun removeAlbum(playlistId: Long) = remove(music.getTracksByPlaylist(playlistId).first().map { it.id })

    /** "Remove from phone" on a playlist: its list and its songs' copies, but not those another saved playlist has. */
    suspend fun removePlaylist(playlistId: Long) {
        val folder = folder ?: return
        withContext(Dispatchers.IO + NonCancellable) {
            files.withLock {
                val list = dao.playlists().firstOrNull { it.playlistId == playlistId }
                val file = list?.uri?.let { uri -> folder.texts().firstOrNull { it.uri == uri } }
                removeCopies(folder, dao.songsOnlyIn(playlistId))
                if (file.isAt(PhoneNames.LISTS, list?.displayName)) folder.delete(file!!.uri)
                dao.forgetPlaylists(listOf(playlistId))
            }
        }
    }

    /**
     * The copies of [trackIds] and their lyrics go. By what the folder says is there, never by an address alone: after a
     * restore on another phone a row's address can be some other file's.
     */
    private suspend fun removeCopies(folder: PhoneFolder, trackIds: List<Long>) {
        val songs = folder.songs().associateBy { it.uri }
        val texts = folder.texts().associateBy { it.uri }
        for (ids in trackIds.chunked(CloudDao.BIND_CHUNK)) {
            for (copy in dao.savedOf(ids)) {
                if (songs[copy.uri].isAt(copy.relativePath, copy.displayName)) folder.delete(copy.uri)
                val lyrics = copy.lyricsUri?.let { texts[it] }
                if (lyrics.isAt(copy.relativePath, copy.displayName?.let(PhoneNames::lyricsName))) folder.delete(lyrics!!.uri)
            }
        }
        dao.markRemoved(trackIds)
    }

    /** "Save the downloads you already have". */
    suspend fun saveExisting() {
        dao.askForExisting()
        go()
    }

    /** The "new downloads too" switch. Turned on, the downloads that are here already are noted as not new. */
    suspend fun setSaveNewDownloads(on: Boolean) {
        if (on) noteExisting()
        preference.setSaveNewDownloads(on)
    }

    suspend fun setFormat(format: PhoneCopyFormat) = preference.setFormat(format)

    /** "Try again": the songs that failed, and the ones there was no room for. */
    suspend fun retry() {
        dao.retryFailed()
        go()
    }

    /** Stops, and leaves what was waiting until it is asked for again. What is copied stays. */
    suspend fun cancel() {
        withContext(NonCancellable) {
            dao.stopPending(preference.saveNewDownloads.first())
            runner.stop()
        }
    }

    private fun go() {
        _state.update { it.copy(missingBytes = null) }
        // A run in progress takes what was just asked for with it.
        if (_state.value.running) runner.start() else runner.startNow()
    }

    private suspend fun noteExisting() {
        dao.noteExistingDownloads()
        preference.setNotedLibrary(librarySwaps())
    }

    // ── Watching for songs to copy ──────────────────────────────────────

    /** Starts the copying whenever something waits for it, for as long as the app lives. */
    @OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun start() {
        if (!available || watcher != null) return
        watcher = scope.launch {
            // A database hiccup must not end this until the next app start: watch again.
            while (true) {
                try {
                    // A restored backup swapped the library: its downloads aren't new ones.
                    if (preference.saveNewDownloads.first() && preference.notedLibrary() != librarySwaps()) noteExisting()
                    val songs = preference.saveNewDownloads.flatMapLatest { dao.observePendingCount(it) }.map { it > 0 }
                    combine(songs, observeTextsWaiting(), state, ended) { songsWait, textsWait, now, runs ->
                        ((songsWait || textsWait) && !now.running && now.missingBytes == null) to runs
                    }
                        .distinctUntilChanged()
                        // A playlist's downloads land one after another: one run a moment after the first.
                        .debounce(WATCH_DEBOUNCE_MS)
                        .collect { (wanted, _) -> if (wanted) runner.start() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "watching again: ${e.javaClass.simpleName}")
                    delay(WATCH_RESTART_MS)
                }
            }
        }
    }

    /** Whether lyrics or a playlist's list have to be written. Not looked at during a run, whose every copy changes the lists. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeTextsWaiting(): Flow<Boolean> {
        if (folder?.takesTexts != true) return flowOf(false)
        val lists = dao.observePlaylists().flatMapLatest { saved ->
            if (saved.isEmpty()) flowOf(false) else dao.observePlaylistSongs().map { outdated(saved, it).isNotEmpty() }
        }
        return state.map { it.running }.distinctUntilChanged().flatMapLatest { running ->
            if (running) flowOf(false) else combine(dao.observeLyricsWaiting(), lists) { lyrics, outdated -> lyrics || outdated }
        }
    }

    // ── Copying ─────────────────────────────────────────────────────────

    /**
     * Copies everything that waits, one song at a time, songs that land meanwhile included. A song that fails is left for
     * later and the rest go on; a full phone stops it all. Called by [SaveToPhoneWorker].
     */
    suspend fun run(onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }) {
        val folder = folder ?: return
        runs.withLock {
            _state.value = SaveToPhoneState(running = true)
            try {
                val missing = withContext(Dispatchers.IO) {
                    copyWaiting(folder, onProgress) ?: if (folder.takesTexts) writeLyrics(folder) ?: writeLists(folder) else null
                }
                _state.update { it.copy(missingBytes = missing) }
            } finally {
                _state.update { it.copy(running = false, done = 0, total = 0) }
                ended.update { it + 1 }
            }
        }
    }

    /** The songs' part of [run]: null when none waits any more, or the bytes missing when the phone is full. */
    private suspend fun copyWaiting(folder: PhoneFolder, onProgress: suspend (Int, Int) -> Unit): Long? {
        files.withLock {
            folder.clearUnfinished()
            source.clearLeftovers()
            forgetGone(folder)
        }
        val tried = HashSet<Long>()
        while (true) {
            val waiting = dao.pending(preference.saveNewDownloads.first()).filter { it.trackId !in tried }
            if (waiting.isEmpty()) return null
            val total = tried.size + waiting.size
            for (song in waiting) {
                currentCoroutineContext().ensureActive()
                _state.update { it.copy(done = tried.size, total = total) }
                onProgress(tried.size, total)
                copy(folder, song)?.let { return it }
                tried += song.trackId
            }
        }
    }

    /** Copies one song; null when that is settled one way or the other, or the bytes missing when the phone is full. */
    private suspend fun copy(folder: PhoneFolder, song: PendingPhoneCopy): Long? {
        if (isSettled(dao.get(song.trackId))) return null
        val job = currentCoroutineContext()
        var needed = song.fileSizeBytes
        try {
            // Not under the lock: an MP3 takes seconds to make, and "Remove from phone" must not wait for it.
            val file = source.of(song, preference.format.first()) ?: throw UnreadableSongException()
            try {
                needed = file.bytes ?: needed
                missingFor(needed)?.let { return it }
                files.withLock { put(folder, song, file, job) }
            } finally {
                file.close()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            job.ensureActive()
            if (isFull(e)) return missingFor(needed) ?: needed.coerceAtLeast(1)
            Log.w(TAG, "a song was not copied: ${e.javaClass.simpleName}")
            dao.markFailed(song.trackId, e.javaClass.simpleName)
        }
        return null
    }

    /** The list is minutes old by the end of a long run: the listener may have taken this one back. */
    private fun isSettled(row: PhoneCopyEntity?): Boolean =
        row?.wish == PhoneCopyWish.REMOVED.name || (row?.attempts ?: 0) >= PhoneCopyDao.MAX_ATTEMPTS

    /** Puts [file] in the Music folder as [song]'s copy, in place of the one it had. */
    private suspend fun put(folder: PhoneFolder, song: PendingPhoneCopy, file: PhoneSong, job: CoroutineContext) {
        val row = dao.get(song.trackId)
        if (isSettled(row)) return
        val place = PhoneNames.placeOf(song.title, song.artist, song.albumArtist, song.album)
        val (name, inTheWay) = nameFor(place, file.ext, folder.songs(place.folder)) { dao.isOtherSongs(it, song.trackId) }
        val own = row?.relativePath?.let { folder.songs(it) }.orEmpty()
            .firstOrNull { it.uri == row?.uri && it.isAt(row.relativePath, row.displayName) }
        val written = (file.open() ?: throw UnreadableSongException()).use { stream ->
            folder.writeSong(place.folder, name, stream, listOfNotNull(own?.uri, inTheWay?.uri).distinct()) { job.isActive }
        }
        job.ensureActive()
        if (written == null) throw UnreadableSongException()
        if (file.bytes != null && written.bytes != file.bytes) {
            // The download changed under the copy: what was written is no song.
            folder.delete(written.uri)
            throw UnreadableSongException()
        }
        withContext(NonCancellable) {
            dao.markSaved(
                trackId = song.trackId,
                uri = written.uri,
                relativePath = written.folder,
                displayName = written.name,
                sizeBytes = written.bytes,
                format = file.format.name.lowercase(),
                sourceSize = song.fileSizeBytes.takeIf { it > 0 } ?: written.bytes,
                sourceTaggedAt = song.metadataEmbeddedAt,
                now = System.currentTimeMillis(),
            )
            row?.lyricsUri?.let { uri ->
                // The song has another name now, and its lyrics are written again under that one.
                val old = row.displayName?.let(PhoneNames::lyricsName)
                if (!written.folder.equals(row.relativePath, ignoreCase = true) || !PhoneNames.lyricsName(written.name).equals(old, ignoreCase = true)) {
                    if (folder.texts().firstOrNull { it.uri == uri }.isAt(row.relativePath, old)) folder.delete(uri)
                }
            }
        }
    }

    /** Writes the lyrics that their songs' copies lack. Null when done, or the bytes missing when the phone is full. */
    private suspend fun writeLyrics(folder: PhoneFolder): Long? {
        val waiting = dao.pendingLyrics()
        if (waiting.isEmpty()) return null
        val there = folder.texts().associateBy { (it.folder + it.name).lowercase() }
        for (song in waiting) {
            currentCoroutineContext().ensureActive()
            files.withLock {
                val row = dao.get(song.trackId)
                val lyrics = dao.lyricsOf(song.trackId)
                val place = row?.relativePath
                val name = row?.displayName?.let(PhoneNames::lyricsName)
                // The copy was removed meanwhile, or the lyrics.
                if (row?.uri == null || place == null || name == null || lyrics == null) return@withLock
                val written = if (!LrcText.hasWords(lyrics)) null else {
                    val text = LrcText.of(song.title, song.artist, song.albumArtist, song.album, song.durationMs, lyrics)
                    writing(text) { folder.writeText(place, name, text, over = there[(place + name).lowercase()]?.uri) }
                        .also { if (it.missing != null) return it.missing }
                        .file
                }
                withContext(NonCancellable) { dao.markLyrics(song.trackId, written?.uri ?: row.lyricsUri, lyrics.fetchedAt) }
            }
        }
        return null
    }

    /** Rewrites the lists of the saved playlists that changed. Null when done, or the bytes missing when the phone is full. */
    private suspend fun writeLists(folder: PhoneFolder): Long? {
        for ((list, text, hash) in outdated(dao.playlists(), dao.playlistSongs())) {
            currentCoroutineContext().ensureActive()
            files.withLock {
                // Taken off the phone meanwhile.
                if (dao.playlists().none { it.playlistId == list.playlistId }) return@withLock
                val there = folder.texts().filter { it.folder.equals(PhoneNames.LISTS, ignoreCase = true) }
                val place = PhoneNames.placeOfList(list.name)
                val own = there.firstOrNull { it.uri == list.uri && it.isAt(PhoneNames.LISTS, list.displayName) }
                val (name, over) = if (own != null && PhoneNames.isNamedAfter(own.name, place.base)) {
                    own.name to own
                } else {
                    nameFor(place, "m3u8", there) { dao.isOtherPlaylists(it, list.playlistId) }
                }
                val result = writing(text) { folder.writeText(place.folder, name, text, over = over?.uri) }
                if (result.missing != null) return result.missing
                val written = result.file
                withContext(NonCancellable) {
                    dao.markPlaylistWritten(
                        playlistId = list.playlistId,
                        uri = written?.uri ?: own?.uri,
                        displayName = written?.name ?: own?.name,
                        hash = hash,
                        now = System.currentTimeMillis(),
                    )
                    // The playlist was renamed: the list under its old name goes.
                    if (written != null && own != null && own.uri != written.uri) folder.delete(own.uri)
                }
            }
        }
        return null
    }

    /** What writing a small file came to: the file, or the bytes missing when the phone is full, or neither. */
    private class TextResult(val file: PhoneFile?, val missing: Long?)

    /**
     * A small file that can't be written is left at that until its text changes: it isn't worth failing the songs for, and
     * trying it again at once would never end.
     */
    private suspend fun writing(text: String, write: () -> PhoneFile?): TextResult = try {
        TextResult(write(), null)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        val bytes = text.length * 2L
        if (isFull(e)) {
            TextResult(null, missingFor(bytes) ?: bytes.coerceAtLeast(1))
        } else {
            Log.w(TAG, "a lyrics or playlist file was not written: ${e.javaClass.simpleName}")
            TextResult(null, null)
        }
    }

    private data class Outdated(val list: SavedPhonePlaylist, val text: String, val hash: String)

    /** The saved playlists whose file isn't what it should be now. One with no song on the phone yet has none. */
    private fun outdated(lists: List<SavedPhonePlaylist>, songs: List<PhonePlaylistSong>): List<Outdated> {
        val byList = songs.groupBy { it.playlistId }
        return lists.mapNotNull { list ->
            val inIt = byList[list.playlistId].orEmpty()
            if (inIt.isEmpty() && list.contentHash == null) return@mapNotNull null
            val text = M3uWriter.write(
                list.name,
                inIt.map { M3uWriter.Song(it.title, it.artist, it.durationMs, M3uWriter.relativePath(PhoneNames.LISTS, it.relativePath, it.displayName)) },
            )
            Outdated(list, text, digest(text)).takeIf { it.hash != list.contentHash }
        }
    }

    private fun digest(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

    /**
     * The name a copy gets at [place], and the file it takes the place of, if any. Another song's copy ([isOthers]) keeps its
     * name, and this one is numbered. A file no song answers for is this song's from before (it was deleted from the library
     * and came back): the new copy replaces it. Playlists' files alike.
     */
    private suspend fun nameFor(
        place: PhonePlace,
        ext: String,
        there: List<PhoneFile>,
        isOthers: suspend (uri: String) -> Boolean,
    ): Pair<String, PhoneFile?> {
        var n = 1
        while (true) {
            val name = PhoneNames.fileName(place.base, ext, n)
            // Whatever its extension: two songs of one name would share their lyrics' file.
            val taken = there.filter { it.name.substringBeforeLast('.').equals(name.substringBeforeLast('.'), ignoreCase = true) }
            if (taken.none { isOthers(it.uri) }) return name to (taken.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: taken.firstOrNull())
            n++
        }
    }

    /** The bytes to free before [bytes] more fit, or null when they do (or the phone doesn't say). */
    private fun missingFor(bytes: Long): Long? = freeBytes()?.let { free -> (bytes + SPARE - free).takeIf { it > 0 } }

    /**
     * The copies that were deleted, renamed or moved from another app are the listener's doing: they aren't made again. A
     * playlist whose list went that way isn't kept up to date any more; its songs stay.
     */
    private suspend fun forgetGone(folder: PhoneFolder) {
        val songs = folder.songs().associateBy { it.uri }
        dao.markRemoved(dao.saved().filterNot { songs[it.uri].isAt(it.relativePath, it.displayName) }.map { it.trackId })
        val written = dao.playlists().filter { it.uri != null }
        if (written.isEmpty() || !folder.takesTexts) return
        val lists = folder.texts().associateBy { it.uri }
        dao.forgetPlaylists(written.filterNot { lists[it.uri].isAt(PhoneNames.LISTS, it.displayName) }.map { it.playlistId })
    }

    private fun PhoneFile?.isAt(relativePath: String?, displayName: String?): Boolean =
        this != null && folder.equals(relativePath, ignoreCase = true) && name.equals(displayName, ignoreCase = true)

    private fun isFull(e: Throwable): Boolean =
        generateSequence(e) { it.cause }.take(8).any { cause ->
            val message = cause.message.orEmpty()
            "ENOSPC" in message || "No space left" in message
        }

    /** For tests: [start]'s watcher outlives the database otherwise. */
    internal fun stopWatching() {
        watcher?.cancel()
        watcher = null
    }

    companion object {
        private const val TAG = "SaveToPhone"

        /** Left free beyond the copies: a phone with no room at all stops working well. */
        const val SPARE = 300_000_000L
        private const val ASK_CHUNK = 50
        private const val WATCH_DEBOUNCE_MS = 2_000L
        private const val WATCH_RESTART_MS = 30_000L
    }
}

/** The room left where the Music folder is; null when the phone doesn't say. */
private fun sharedStorageFreeBytes(): Long? = try {
    @Suppress("DEPRECATION")
    android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path).availableBytes
} catch (e: IllegalArgumentException) {
    null
}

/** The download's file is missing, empty, changed while it was read, or not one another player takes. */
class UnreadableSongException : IllegalStateException("The song's file could not be copied.")
