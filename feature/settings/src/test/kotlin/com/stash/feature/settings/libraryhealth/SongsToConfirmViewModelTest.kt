package com.stash.feature.settings.libraryhealth

import com.stash.core.data.db.dao.DoubtfulSong
import com.stash.core.data.identity.IdentityDoubt
import com.stash.core.data.identity.SongDoubt
import com.stash.core.data.identity.SongIdentities
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SongsToConfirmViewModelTest {

    private val waiting = MutableStateFlow(
        listOf(
            SongDoubt(
                DoubtfulSong(7, "Lithium", "Nirvana", "", 257_000, null, null, "[]"),
                listOf(IdentityDoubt("us", "Lithium", artist = "Nirvana"), IdentityDoubt("uk", "Lithium", artist = "Nirvana")),
            ),
        ),
    )
    private val identities = mockk<SongIdentities>(relaxed = true) { every { toConfirm } returns waiting }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `a song leaves the list once it is answered`() = runTest {
        coEvery { identities.confirm(7, "uk", any()) } coAnswers { waiting.value = emptyList(); true }
        val vm = SongsToConfirmViewModel(identities)
        assertEquals(7L, vm.state.first { !it.loading }.songs.single().song.id)

        vm.confirm(7, "uk")

        assertTrue(vm.state.first { !it.loading && it.songs.isEmpty() }.songs.isEmpty())
    }

    @Test fun `none of these is kept too, and a failed write doesn't crash`() = runTest {
        coEvery { identities.noneOfThese(7, any()) } throws IllegalStateException("disk full")
        val vm = SongsToConfirmViewModel(identities)

        vm.noneOfThese(7)

        coVerify(exactly = 1) { identities.noneOfThese(7, any()) }
        assertEquals(1, vm.state.first { !it.loading }.songs.size)
    }

    @Test fun `a list that can't be read is an empty one`() = runTest {
        every { identities.toConfirm } returns flow { throw IllegalStateException("no table") }

        assertTrue(SongsToConfirmViewModel(identities).state.first { !it.loading }.songs.isEmpty())
    }
}
