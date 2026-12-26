package com.stash.feature.home.mixes

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.dao.PlaylistDao
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.smartmix.MixKey
import com.stash.core.data.smartmix.MixKind
import com.stash.core.data.smartmix.MixParams
import com.stash.core.data.smartmix.MixRepository
import com.stash.core.data.smartmix.SmartMix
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
class SmartMixesViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = mockk<MixRepository>()
    private val music = mockk<MusicRepository>()
    private val playlists = mockk<PlaylistDao>(relaxed = true)
    private val player = mockk<PlayerRepository>(relaxed = true)
    private var made = CompletableDeferred<Boolean>()

    private val weekly = SmartMix(
        MixKey(MixKind.WEEKLY), 7, "Weekly Mix", null, 40, 1L, MixParams(), hasEarlier = true, hasLater = false, hiddenFromHome = false,
    )

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { repository.observe() } returns flowOf(listOf(weekly))
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SmartMixesViewModel(repository, music, playlists, player) { made.await() }

    /** What it says, as it says it. */
    private fun TestScope.said(vm: SmartMixesViewModel): List<SmartMixesViewModel.Message> {
        val all = mutableListOf<SmartMixesViewModel.Message>()
        backgroundScope.launch(dispatcher) { vm.messages.collect { all += it } }
        return all
    }

    @Test fun `a mix plays from its first song, under its name`() = runTest(dispatcher) {
        val songs = listOf(Track(id = 1, title = "A", artist = "B"), Track(id = 2, title = "C", artist = "D"))
        every { music.getTracksByPlaylist(7) } returns flowOf(songs)
        viewModel().play(weekly)
        coVerify { player.setQueue(songs, startIndex = 0, source = PlaybackSource.Playlist(7, "Weekly Mix")) }
    }

    @Test fun `making one again says so while it does, and how it went`() = runTest(dispatcher) {
        val vm = viewModel()
        val said = said(vm)
        vm.renew(weekly)
        vm.renew(weekly) // a second tap asks nothing more
        assertThat(vm.making.value).containsExactly(weekly.key)
        assertThat(said).isEmpty()
        made.complete(true)
        assertThat(said).containsExactly(SmartMixesViewModel.Message(R.string.home_smart_made, "Weekly Mix"))
        assertThat(vm.making.value).isEmpty()
        made = CompletableDeferred(false)
        vm.renew(weekly)
        assertThat(said.map { it.text }).containsExactly(R.string.home_smart_made, R.string.home_smart_not_made).inOrder()
    }

    @Test fun `going back to the one before says whether it could`() = runTest(dispatcher) {
        coEvery { repository.showOther(weekly.key, later = false) } returns true
        coEvery { repository.showOther(weekly.key, later = true) } returns false
        val vm = viewModel()
        val said = said(vm)
        vm.showEarlier(weekly)
        vm.showLater(weekly)
        assertThat(said.map { it.text }).containsExactly(R.string.home_smart_changed, R.string.home_smart_gone).inOrder()
    }

    @Test fun `hidden from Home it stays in the library`() = runTest(dispatcher) {
        viewModel().hideFromHome(weekly)
        coVerify { playlists.setHomeVisibility(7, hidden = true, pinnedAt = null) }
    }
}
