package com.stash.feature.home.mixes

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.genre.ArtistGenreIndex
import com.stash.core.data.genre.ArtistGenreRepository
import com.stash.core.data.genre.WeightedGenre
import com.stash.core.data.smartmix.MixRepository
import com.stash.core.data.smartmix.MixTaste
import com.stash.core.model.Track
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MixFeedbackViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = mockk<MixRepository>(relaxed = true)
    private val genres = mockk<ArtistGenreRepository>()
    private val index = mockk<ArtistGenreIndex>()

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { genres.genreIndex } returns flowOf(index)
        every { index.genresFor(any()) } returns null
        every { index.genresFor("Slowdive") } returns listOf(WeightedGenre("dream pop", 0.4f), WeightedGenre("shoegaze", 1f))
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = MixFeedbackViewModel(repository, genres)

    @Test fun `it asks about the song, its artist and their main genre`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.ask(Track(id = 1, title = "Alison", artist = "Slowdive, Someone"))
        assertThat(vm.question.value).isEqualTo(MixFeedbackViewModel.Question("Alison", "Slowdive", "Slowdive, Someone", "shoegaze"))
        vm.ask(Track(id = 2, title = "Song", artist = "Nobody"))
        assertThat(vm.question.value!!.genre).isNull()
        vm.dismiss()
        assertThat(vm.question.value).isNull()
        coVerify(exactly = 0) { repository.say(any()) }
    }

    @Test fun `an answer is kept, said, and the question goes`() = runTest(dispatcher) {
        val vm = viewModel()
        val said = mutableListOf<MixTaste>()
        backgroundScope.launch(dispatcher) { vm.kept.collect { said += it } }
        vm.ask(Track(id = 1, title = "Alison", artist = "Slowdive"))
        vm.keep(MixTaste.LessArtist("Slowdive"))
        assertThat(vm.question.value).isNull()
        assertThat(said).containsExactly(MixTaste.LessArtist("Slowdive"))
        coVerify { repository.say(MixTaste.LessArtist("Slowdive")) }
    }
}
