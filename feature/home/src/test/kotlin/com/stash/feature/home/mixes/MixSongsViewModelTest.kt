package com.stash.feature.home.mixes

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.prefs.MixLeaningPreference
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.smartmix.MixIdea
import com.stash.core.data.smartmix.MixKey
import com.stash.core.data.smartmix.MixKind
import com.stash.core.data.smartmix.MixLeaning
import com.stash.core.data.smartmix.MixParams
import com.stash.core.data.smartmix.MixReason
import com.stash.core.data.smartmix.MixRepository
import com.stash.core.data.smartmix.MixSongs
import com.stash.core.data.smartmix.SmartMix
import com.stash.core.data.social.LikeCoordinator
import com.stash.core.media.PlayerRepository
import com.stash.core.model.PlaybackSource
import com.stash.core.model.Track
import com.stash.feature.home.R
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MixSongsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = mockk<MixRepository>()
    private val music = mockk<MusicRepository>()
    private val leanings = mockk<MixLeaningPreference>()
    private val likes = mockk<LikeCoordinator>(relaxed = true)
    private val player = mockk<PlayerRepository>(relaxed = true)
    private val leaning = MutableStateFlow(MixLeaning.BALANCED)
    private var made = CompletableDeferred<Boolean>()
    private val asked = mutableListOf<MixKey>()

    private val songs = listOf(Track(id = 1, title = "A", artist = "B"), Track(id = 2, title = "C", artist = "D", stashLikedAt = 5L))
    private val idea = MixIdea("E", "F", null)

    private fun mix(kind: MixKind) =
        SmartMix(MixKey(kind), 7, "The mix", null, 2, 1L, MixParams(), hasEarlier = false, hasLater = false, hiddenFromHome = false)

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { repository.observe() } returns flowOf(listOf(mix(MixKind.WEEKLY)))
        every { repository.observeSongs(any()) } returns flowOf(MixSongs(mapOf(1L to MixReason.Liked), listOf(idea)))
        every { music.getTracksByPlaylist(7) } returns flowOf(songs)
        every { leanings.observe(any()) } returns leaning
        coEvery { leanings.set(any(), any()) } answers { leaning.value = secondArg() }
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(playlistId: Long = 7): MixSongsViewModel =
        MixSongsViewModel(playlistId, repository, music, leanings, likes, player) { asked += it; made.await() }
            .also { vm -> backgroundScope.launch(dispatcher) { vm.state.collect { } } }

    @Test fun `each song says why it is there, and what couldn't be is apart`() = runTest(dispatcher) {
        val state = viewModel().state.value!!
        assertThat(state.songs).containsExactly(MixSong(songs[0], MixReason.Liked), MixSong(songs[1], null)).inOrder()
        assertThat(state.ideas).containsExactly(idea)
        assertThat(state.leaning).isEqualTo(MixLeaning.BALANCED)
        assertThat(viewModel(playlistId = 8).state.value).isNull() // some other playlist
    }

    @Test fun `My Taste has nowhere to lean`() = runTest(dispatcher) {
        every { repository.observe() } returns flowOf(listOf(mix(MixKind.MY_TASTE)))
        assertThat(viewModel().state.value!!.leaning).isNull()
    }

    @Test fun `a song plays the mix from there, and its heart turns over`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.play(1)
        coVerify { player.setQueue(songs, startIndex = 1, source = PlaybackSource.Playlist(7, "The mix")) }
        vm.like(songs[0])
        vm.like(songs[1])
        coVerify { likes.setLiked(1, true) }
        coVerify { likes.setLiked(2, false) }
    }

    @Test fun `another leaning is kept and makes the mix again, once`() = runTest(dispatcher) {
        val vm = viewModel()
        val said = mutableListOf<Int>()
        backgroundScope.launch(dispatcher) { vm.messages.collect { said += it } }
        vm.lean(MixLeaning.BALANCED) // the one there is
        assertThat(asked).isEmpty()
        vm.lean(MixLeaning.VARIED)
        vm.lean(MixLeaning.FAMILIAR) // it is being made
        vm.renew()
        assertThat(asked).containsExactly(MixKey(MixKind.WEEKLY))
        assertThat(vm.state.value!!.leaning to vm.state.value!!.making).isEqualTo(MixLeaning.VARIED to true)
        made.complete(false)
        assertThat(said).containsExactly(R.string.home_smart_not_made)
        assertThat(vm.state.value!!.making).isFalse()
    }
}
