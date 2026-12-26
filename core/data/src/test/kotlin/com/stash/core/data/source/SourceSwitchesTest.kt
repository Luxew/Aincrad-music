package com.stash.core.data.source

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.backcover.CoverArtArchiveClientImpl
import com.stash.core.data.backcover.DiscogsClientImpl
import com.stash.core.data.musicbrainz.MusicBrainzClientImpl
import com.stash.core.data.prefs.RadioEnginePreference
import com.stash.core.data.prefs.SourcesPreference
import com.stash.core.data.radio.RadioEngine
import com.stash.core.data.radio.RadioEngineId
import com.stash.core.data.radio.RadioEngines
import com.stash.core.data.radio.RadioSeed
import com.stash.core.data.radio.RadioStation
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.smartmix.RelatedArtist
import com.stash.core.data.smartmix.SeedArtist
import com.stash.core.data.smartmix.SeedSong
import com.stash.core.data.smartmix.YouTubeMusicCandidates
import com.stash.core.model.Track
import com.stash.data.ytmusic.CanonicalMatch
import com.stash.data.ytmusic.YTMusicApiClient
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** Settings › Music information: a source switched off is never asked, whoever wants it. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class SourceSwitchesTest {

    private var asked = 0

    /** Counts what would go out, and sends nothing. */
    private val network = OkHttpClient.Builder().addInterceptor(Interceptor { asked++; throw IOException("no network in tests") }).build()

    private fun allBut(vararg off: OutsideSource) = SourceSwitches { it !in off }

    @Test fun `local only is no to all of them, and keeps what each switch said`() {
        val choice = SourceChoice(localOnly = false, off = setOf(OutsideSource.LISTENBRAINZ))
        assertThat(OutsideSource.entries.filterNot(choice::on)).containsExactly(OutsideSource.LISTENBRAINZ)
        assertThat(OutsideSource.entries.filter(choice.copy(localOnly = true)::on)).isEmpty()
        assertThat(OutsideSource.entries.map { OutsideSource.fromKey(it.key) }).isEqualTo(OutsideSource.entries)
    }

    @Test fun `what is chosen is kept`() = runTest {
        val preference = SourcesPreference(ApplicationProvider.getApplicationContext<Context>())
        assertThat(OutsideSource.entries.all { preference.on(it) }).isTrue()
        preference.set(OutsideSource.WIKIPEDIA, on = false)
        preference.set(OutsideSource.MUSICBRAINZ, on = false)
        preference.set(OutsideSource.MUSICBRAINZ, on = true)
        assertThat(preference.choice.first()).isEqualTo(SourceChoice(off = setOf(OutsideSource.WIKIPEDIA)))
        preference.setLocalOnly(true)
        assertThat(preference.on(OutsideSource.YOUTUBE_MUSIC)).isFalse()
        preference.setLocalOnly(false)
        assertThat(preference.on(OutsideSource.YOUTUBE_MUSIC)).isTrue()
        assertThat(preference.on(OutsideSource.WIKIPEDIA)).isFalse()
    }

    @Test fun `MusicBrainz and the sources of covers send nothing when off`() = runTest {
        val musicBrainz = MusicBrainzClientImpl(network, TestVersion, NO_CACHE, allBut(OutsideSource.MUSICBRAINZ))
        assertThat(musicBrainz.searchArtists("Low")).isNull()
        val covers = CoverArtArchiveClientImpl(network, TestVersion, NO_CACHE, allBut(OutsideSource.COVER_ART_ARCHIVE))
        assertThat(covers.release("mbid")).isNull()
        val discogs = DiscogsClientImpl(network, TestVersion, allBut(OutsideSource.COVER_ART_ARCHIVE))
        assertThat(discogs.release(1)).isNull()
        assertThat(discogs.pixels("https://i.discogs.com/cover.jpeg")).isNull()
        assertThat(asked).isEqualTo(0)
    }

    @Test fun `YouTube Music gives no ideas when off, and still finds a song that was asked for`() = runTest {
        val yt = mockk<YTMusicApiClient>()
        coEvery { yt.searchCanonicalMatch(any(), any()) } returns CanonicalMatch("aaaaaaaaaaa", null)
        val source = YouTubeMusicCandidates(yt, allBut(OutsideSource.YOUTUBE_MUSIC))
        assertThat(source.relatedArtists(SeedArtist("Low"), RadioDepth.MIXED)).isEmpty()
        assertThat(source.relatedSongs(SeedSong("Words", "Low"))).isEmpty()
        assertThat(source.songsBy(RelatedArtist("Low", 1.0, "UCLow"))).isEmpty()
        coVerify(exactly = 0) { yt.getArtistPage(any()) }
        coVerify(exactly = 0) { yt.getRelatedSongs(any()) }
        assertThat(source.find(SeedSong("Words", "Low"))?.videoId).isEqualTo("aaaaaaaaaaa")
    }

    @Test fun `with YouTube Music off a radio is the app's own, whatever was chosen, and no other is tried`() = runTest {
        val started = ArrayList<RadioEngineId>()
        fun engine(which: RadioEngineId) = object : RadioEngine {
            override val id = which
            override suspend fun start(seed: RadioSeed): Pair<RadioStation, List<Track>> {
                started += which
                return object : RadioStation {
                    override suspend fun nextBatch(): List<Track> = emptyList()
                } to emptyList()
            }
        }
        val chosen = object : RadioEnginePreference {
            override val engine = flowOf(RadioEngineId.YOUTUBE_MUSIC)
            override suspend fun current() = RadioEngineId.YOUTUBE_MUSIC
            override suspend fun setEngine(id: RadioEngineId) = Unit
        }
        val engines = RadioEngines(RadioEngineId.entries.map(::engine).toSet(), chosen, allBut(OutsideSource.YOUTUBE_MUSIC))
        assertThat(engines.active().id).isEqualTo(RadioEngineId.STASH)
        assertThat(engines.start(RadioSeed.Song("T", "A")).second).isEmpty()
        assertThat(started).containsExactly(RadioEngineId.STASH)
    }
}
