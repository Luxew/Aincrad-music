package com.stash.feature.settings

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.dao.ScrobbleStatusCount
import com.stash.core.data.db.entity.ScrobbleStatus
import com.stash.core.data.lastfm.LastFmKeyOrigin
import com.stash.core.data.lastfm.LastFmKeySave
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Settings › Last.fm's key and tally ([LastFmKeyViewModel]). */
class LastFmKeyViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val origin = MutableStateFlow(LastFmKeyOrigin.NONE)
    private val counts = MutableStateFlow(emptyList<ScrobbleStatusCount>())
    private var nextSave = LastFmKeySave.SAVED
    private val typed = mutableListOf<Pair<String, String>>()
    private var removed = 0

    private fun viewModel() = LastFmKeyViewModel(
        origin = origin,
        counts = counts,
        saveKey = { key, secret ->
            typed += key to secret
            if (nextSave == LastFmKeySave.SAVED) origin.value = LastFmKeyOrigin.OWN
            nextSave
        },
        removeKey = { removed++ },
    )

    @Test fun `the card shows whose key is in force and what Last_fm did with the listens`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        origin.value = LastFmKeyOrigin.BUILD
        counts.value = listOf(
            ScrobbleStatusCount(ScrobbleStatus.SENT, 40),
            ScrobbleStatusCount(ScrobbleStatus.REJECTED, 3),
            ScrobbleStatusCount(ScrobbleStatus.PENDING, 5),
            ScrobbleStatusCount(ScrobbleStatus.INELIGIBLE, 2),
        )

        assertThat(vm.state.value.origin).isEqualTo(LastFmKeyOrigin.BUILD)
        assertThat(vm.state.value.sent).isEqualTo(40)
        assertThat(vm.state.value.rejected).isEqualTo(3)
    }

    @Test fun `a saved key closes the dialog and takes over`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        vm.save("key", "secret")

        assertThat(typed).containsExactly("key" to "secret")
        assertThat(vm.state.value.saves).isEqualTo(1)
        assertThat(vm.state.value.error).isNull()
        assertThat(vm.state.value.saving).isFalse()
        assertThat(vm.state.value.origin).isEqualTo(LastFmKeyOrigin.OWN)
    }

    @Test fun `a key refused keeps the dialog open with the reason, until it closes`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        nextSave = LastFmKeySave.INVALID

        vm.save("nope", "nope")

        assertThat(vm.state.value.error).isEqualTo(LastFmKeySave.INVALID)
        assertThat(vm.state.value.saves).isEqualTo(0)

        nextSave = LastFmKeySave.FAILED
        vm.save("key", "secret")
        assertThat(vm.state.value.error).isEqualTo(LastFmKeySave.FAILED)

        vm.onDialogClosed()
        assertThat(vm.state.value.error).isNull()
    }

    @Test fun `remove asks for the listener's key to go`() = runTest {
        val vm = viewModel()

        vm.remove()

        assertThat(removed).isEqualTo(1)
    }

    @Test fun `a tally that cannot be read shows none instead of breaking the card`() = runTest {
        val vm = LastFmKeyViewModel(
            origin = origin,
            counts = flow { throw IllegalStateException("database closed") },
            saveKey = { _, _ -> LastFmKeySave.SAVED },
            removeKey = {},
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        origin.value = LastFmKeyOrigin.OWN

        assertThat(vm.state.value.origin).isEqualTo(LastFmKeyOrigin.OWN)
        assertThat(vm.state.value.sent).isEqualTo(0)
    }
}
