package com.stash.core.data.db.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.smartmix.MixTaste
import com.stash.core.data.smartmix.MixTaste.Companion.toRow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MixTasteDaoTest {

    private lateinit var db: StashDatabase
    private val dao get() = db.mixTasteDao()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun tearDown() = db.close()

    private suspend fun said() = dao.observe().first().map { MixTaste.of(it) }

    @Test fun `what was said reads back, the last first`() = runTest {
        val all = listOf(
            MixTaste.NotSong("Words", "Low"), MixTaste.NotArtist("Ride"), MixTaste.LessArtist("Lush"), MixTaste.LessGenre("dub"),
        )
        all.forEachIndexed { i, t -> dao.put(t.toRow(i.toLong())) }
        assertThat(said()).containsExactlyElementsIn(all.reversed()).inOrder()
    }

    @Test fun `the last word about an artist is the one that counts, however the name is written`() = runTest {
        dao.put(MixTaste.LessArtist("The Cure").toRow(1))
        dao.put(MixTaste.NotArtist("the cure").toRow(2))
        assertThat(said()).containsExactly(MixTaste.NotArtist("the cure"))
        // An artist and a genre of one name are two things.
        dao.put(MixTaste.LessGenre("cure").toRow(3))
        assertThat(said()).hasSize(2)
    }

    @Test fun `taken back it is gone, and nothing else is`() = runTest {
        dao.put(MixTaste.NotSong("Words", "Low").toRow(1))
        dao.put(MixTaste.NotArtist("Low").toRow(2))
        MixTaste.NotSong("Words", "Low").toRow(0).let { dao.delete(it.kind, it.about) }
        assertThat(said()).containsExactly(MixTaste.NotArtist("Low"))
    }
}
