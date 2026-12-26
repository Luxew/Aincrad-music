package com.stash.core.data.sync.workers

import android.content.Context
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.blocklist.BlocklistGuard
import com.stash.core.data.db.dao.DiscoveryQueueDao
import com.stash.core.data.db.dao.ListeningEventDao
import com.stash.core.data.db.dao.PlaylistDao
import com.stash.core.data.db.dao.StashMixRecipeDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.dao.TrackSkipEventDao
import com.stash.core.data.db.entity.StashMixRecipeEntity
import com.stash.core.data.lastfm.LastFmApiClient
import com.stash.core.data.lastfm.LastFmCredentials
import com.stash.core.data.lastfm.LastFmSessionPreference
import com.stash.core.data.mix.MixGenerator
import com.stash.core.data.mix.MixGenerator.DiscoveryCandidate
import com.stash.core.data.mix.MixSeedGenerator
import com.stash.core.data.mix.TagPoolBuilder
import com.stash.core.data.mix.v2.MixPicks
import com.stash.core.data.mix.v2.MixPool
import com.stash.core.data.prefs.DownloadNetworkPreference
import com.stash.core.data.smartmix.NewSongs
import com.stash.core.data.sync.TrackMatcher
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

/** The mixes of a phone where nothing is read from Last.fm: every new song comes from [NewSongs]. */
class StashMixRefreshWorkerNewSongsTest {

    private val appContext: Context = mockk(relaxed = true)
    private val recipeDao: StashMixRecipeDao = mockk(relaxed = true)
    private val trackDao: TrackDao = mockk(relaxed = true)
    private val mixGenerator: MixGenerator = mockk(relaxed = true)
    private val seedGenerator: MixSeedGenerator = mockk()
    private val lastFmApiClient: LastFmApiClient = mockk()
    private val trackSkipEventDao: TrackSkipEventDao = mockk(relaxed = true)
    private val trackMatcher: TrackMatcher = mockk()

    private var asked: MixPicks? = null
    private var on = true
    private val newSongs = object : NewSongs {
        override suspend fun canLook() = on
        override suspend fun nearArtists(artists: List<String>) = listOf(DiscoveryCandidate("Near", "Song", artists.firstOrNull().orEmpty()))
        override suspend fun nearSongs(songs: List<Pair<String, String>>) = listOf(DiscoveryCandidate("Beside", "Song", "seed"))
        override suspend fun fitting(picks: MixPicks): MixPool.Built {
            asked = picks
            return MixPool.Built(listOf(MixPool.Song("Fits", "Song", 1f)), 1)
        }
    }

    @Before fun setUp() {
        coEvery { trackMatcher.canonicalArtist(any()) } answers { firstArg<String>().lowercase() }
        coEvery { trackMatcher.canonicalTitle(any()) } answers { firstArg<String>().lowercase() }
        coEvery { trackDao.getLibraryCanonicalKeys() } returns emptyList()
        coEvery { trackSkipEventDao.getEarlySkipBannedCanonicalKeys(any(), any(), any()) } returns emptyList()
        coEvery { mixGenerator.computeUserTopTags(any()) } returns listOf("shoegaze", "jazz")
    }

    private suspend fun refresh(recipe: StashMixRecipeEntity): List<DiscoveryCandidate> {
        val queued = ArrayList<DiscoveryCandidate>()
        coEvery { mixGenerator.queueDiscoveryCandidates(any(), any(), any()) } answers { queued += secondArg<List<DiscoveryCandidate>>() }
        coEvery { recipeDao.getById(recipe.id) } returns recipe
        coEvery { recipeDao.getActive() } returns listOf(recipe)
        val params: WorkerParameters = mockk(relaxed = true) {
            coEvery { inputData } returns workDataOf(StashMixRefreshWorker.KEY_RECIPE_ID to recipe.id)
        }
        StashMixRefreshWorker(
            appContext, params,
            recipeDao, mockk<PlaylistDao>(relaxed = true), mockk<DiscoveryQueueDao>(relaxed = true), mockk<ListeningEventDao>(relaxed = true),
            trackDao, mixGenerator, seedGenerator, lastFmApiClient,
            mockk<LastFmCredentials> { coEvery { canRead } returns false },
            mockk<LastFmSessionPreference> { coEvery { session } returns flowOf(null) },
            mockk<BlocklistGuard>(relaxed = true), trackSkipEventDao, TagPoolBuilder(lastFmApiClient), trackMatcher,
            mockk<DownloadNetworkPreference>(relaxed = true), mockk(relaxed = true), newSongs = newSongs,
        ).doWork()
        return queued
    }

    private fun recipe(strategy: String, tags: String = "", algo: Int = 2) = StashMixRecipeEntity(
        id = 7, name = "Mix", includeTagsCsv = tags, moodKeysCsv = "", discoveryRatio = 0.85f, targetLength = 40,
        seedStrategy = strategy, isBuiltin = false, isActive = true, algo = algo,
    )

    @Test fun `a mix of the Mix Builder looks for songs that are what was picked`() = runTest {
        assertThat(refresh(recipe("TAG_GRAPH", "shoegaze")).map { it.artist }).contains("Fits")
        assertThat(asked?.genres).containsExactly("shoegaze")
        coVerify(exactly = 0) { seedGenerator.generate(any(), any(), any(), any(), any()) }
    }

    @Test fun `an older mix does the same, and one that names nothing is of the listener's own genres`() = runTest {
        assertThat(refresh(recipe("TAG_GRAPH", "jazz", algo = 1)).map { it.artist }).contains("Fits")
        assertThat(asked?.genres).containsExactly("jazz")
        refresh(recipe("TAG_GRAPH", algo = 1))
        assertThat(asked?.genres).containsExactly("shoegaze", "jazz").inOrder()
        assertThat(asked?.blend).isTrue()
    }

    @Test fun `with every source off nothing is looked for, and the mix is still made`() = runTest {
        on = false
        assertThat(refresh(recipe("TAG_GRAPH", "shoegaze"))).isEmpty()
        coVerify(atLeast = 1) { mixGenerator.generate(any(), any(), any()) }
    }
}
