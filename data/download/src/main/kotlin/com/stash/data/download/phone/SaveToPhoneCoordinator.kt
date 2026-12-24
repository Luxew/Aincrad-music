package com.stash.data.download.phone

import android.content.Context
import android.os.Build
import android.util.Log
import com.stash.core.data.db.LibrarySwaps
import com.stash.core.data.db.dao.CloudDao
import com.stash.core.data.db.dao.PendingPhoneCopy
import com.stash.core.data.db.dao.PhoneCopyCount
import com.stash.core.data.db.dao.PhoneCopyDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.entity.PhoneCopyWish
import com.stash.core.data.library.findLibraryCopy
import com.stash.core.data.prefs.PhoneCopyPreference
import com.stash.core.data.repository.DownloadRequestResult
import com.stash.core.data.repository.MusicRepository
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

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
)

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
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        dao: PhoneCopyDao,
        tracks: TrackDao,
        music: MusicRepository,
        preference: PhoneCopyPreference,
        source: DownloadedSongSource,
        runner: SaveToPhoneScheduler,
    ) : this(
        dao, tracks, music, preference, source, runner,
        folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) PhoneMusicFolder(context.contentResolver) else null,
        librarySwaps = { LibrarySwaps.count(context) },
        freeBytes = ::sharedStorageFreeBytes,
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
    val unsavedDownloads: Flow<PhoneCopyCount> get() = dao.observeUnsavedDownloads()
    val failed: Flow<Int> get() = dao.observeFailedCount()

    fun isSaved(trackId: Long): Flow<Boolean> = dao.observeSaved(trackId)

    // ── What the listener asks for ──────────────────────────────────────

    /** "Save to phone" on [songs]. One that isn't downloaded is downloaded first, and copied when it lands. */
    suspend fun save(songs: List<Track>): SaveToPhoneResult {
        var result = SaveToPhoneResult()
        val wanted = ArrayList<Long>()
        for (song in songs.distinctBy { it.id }) {
            if (song.isScannedSong) continue
            val id = music.ensureTrackPersisted(song)
            val row = tracks.getById(id)
            if (row == null) {
                result = result.copy(refused = result.refused + 1)
            } else if (row.isDownloaded && row.filePath != null) {
                wanted += id
                result = result.copy(copying = result.copying + 1)
            } else {
                when (music.requestDownload(id)) {
                    DownloadRequestResult.QUEUED -> {
                        wanted += id
                        result = result.copy(downloading = result.downloading + 1)
                    }
                    // Another row of the same song has the file: that one is copied.
                    DownloadRequestResult.ALREADY_ON_PHONE -> {
                        val other = tracks.findLibraryCopy(
                            title = row.title,
                            artist = row.artist,
                            durationMs = row.durationMs,
                            youtubeId = row.youtubeId,
                            soundCloudId = row.soundCloudId,
                            excludeTrackId = row.id,
                            explicit = row.explicit,
                        )
                        if (other != null) wanted += other.id
                        result = if (other != null) result.copy(copying = result.copying + 1) else result.copy(refused = result.refused + 1)
                    }
                    DownloadRequestResult.NOT_QUEUED -> result = result.copy(refused = result.refused + 1)
                }
            }
        }
        dao.ask(wanted)
        go()
        return result
    }

    /** "Remove from phone": only the copies go; the songs stay in Aincrad. Throws when the phone doesn't answer, nothing removed. */
    suspend fun remove(trackIds: List<Long>) {
        val folder = folder ?: return
        withContext(Dispatchers.IO + NonCancellable) {
            files.withLock {
                // By what the folder says is there, never by an address alone: after a restore on another phone a row's
                // address can be some other file's.
                val there = folder.songs().associateBy { it.uri }
                for (ids in trackIds.chunked(CloudDao.BIND_CHUNK)) {
                    for (copy in dao.savedOf(ids)) {
                        if (there[copy.uri].isCopy(copy.relativePath, copy.displayName)) folder.delete(copy.uri)
                    }
                }
                dao.markRemoved(trackIds)
            }
        }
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
                    val waiting = preference.saveNewDownloads.flatMapLatest { dao.observePendingCount(it) }
                    combine(waiting, state, ended) { songs, now, runs ->
                        (songs > 0 && !now.running && now.missingBytes == null) to runs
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
                val missing = withContext(Dispatchers.IO) { copyWaiting(folder, onProgress) }
                _state.update { it.copy(missingBytes = missing) }
            } finally {
                _state.update { it.copy(running = false, done = 0, total = 0) }
                ended.update { it + 1 }
            }
        }
    }

    /** [run]'s work: null when nothing waits any more, or the bytes missing when the phone is full. */
    private suspend fun copyWaiting(folder: PhoneFolder, onProgress: suspend (Int, Int) -> Unit): Long? {
        files.withLock {
            folder.clearUnfinished()
            forgetGone(folder.songs())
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
                files.withLock { copy(folder, song) }?.let { return it }
                tried += song.trackId
            }
        }
    }

    /** Copies one song; null when that is settled one way or the other, or the bytes missing when the phone is full. */
    private suspend fun copy(folder: PhoneFolder, song: PendingPhoneCopy): Long? {
        // The list is minutes old by the end of a long run: the listener may have taken this one back.
        val row = dao.get(song.trackId)
        if (row?.wish == PhoneCopyWish.REMOVED.name || (row?.attempts ?: 0) >= PhoneCopyDao.MAX_ATTEMPTS) return null
        val job = currentCoroutineContext()
        var needed = song.fileSizeBytes
        try {
            val file = source.of(song) ?: throw UnreadableSongException()
            try {
                needed = file.bytes ?: needed
                missingFor(needed)?.let { return it }
                val place = PhoneNames.placeOf(song.title, song.artist, song.albumArtist, song.album)
                val (name, inTheWay) = nameFor(place, file.ext, song.trackId, folder.songs(place.folder))
                val own = row?.relativePath?.let { folder.songs(it) }.orEmpty()
                    .firstOrNull { it.uri == row?.uri && it.isCopy(row.relativePath, row.displayName) }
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
                        format = FORMAT_ORIGINAL,
                        sourceSize = song.fileSizeBytes.takeIf { it > 0 } ?: written.bytes,
                        sourceTaggedAt = song.metadataEmbeddedAt,
                        now = System.currentTimeMillis(),
                    )
                }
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

    /**
     * The name [trackId]'s copy gets, and the file it takes the place of, if any. Another song's copy keeps its name, and
     * this one is numbered. A file no song answers for is this song's from before (it was deleted from the library and
     * came back): the new copy replaces it.
     */
    private suspend fun nameFor(place: PhonePlace, ext: String, trackId: Long, there: List<PhoneFile>): Pair<String, PhoneFile?> {
        var n = 1
        while (true) {
            val name = PhoneNames.fileName(place.base, ext, n)
            val taken = there.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return name to null
            if (!dao.isOtherSongs(taken.uri, trackId)) return name to taken
            n++
        }
    }

    /** The bytes to free before [bytes] more fit, or null when they do (or the phone doesn't say). */
    private fun missingFor(bytes: Long): Long? = freeBytes()?.let { free -> (bytes + SPARE - free).takeIf { it > 0 } }

    /** The copies that were deleted, renamed or moved from another app are the listener's doing: they aren't made again. */
    private suspend fun forgetGone(there: List<PhoneFile>) {
        val byUri = there.associateBy { it.uri }
        dao.markRemoved(dao.saved().filterNot { byUri[it.uri].isCopy(it.relativePath, it.displayName) }.map { it.trackId })
    }

    private fun PhoneFile?.isCopy(relativePath: String?, displayName: String?): Boolean =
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
        const val FORMAT_ORIGINAL = "original"

        /** Left free beyond the copies: a phone with no room at all stops working well. */
        const val SPARE = 300_000_000L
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
