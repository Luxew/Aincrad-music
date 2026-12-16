package com.stash.data.download.lossless.qbdlx

import com.google.common.truth.Truth.assertThat
import com.stash.core.model.discovery.QobuzDiscoveryStatus
import com.stash.data.download.lossless.TrackQuery
import com.stash.data.download.lossless.qbdlx.di.QbdlxModule
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Test

class QobuzDisabledTest {
    private val config = QbdlxModule.provideQobuzConfig()
    private val http = mockk<OkHttpClient>()
    private val web = QobuzWebCredentialsClient(http, config)
    private val signing = mockk<QbdlxSigningResolver>()
    private val api = QbdlxApiClient(http, QbdlxSigner(), signing, web, config)

    @After fun noRequests() {
        verify(exactly = 0) { http.newCall(any()) }
    }

    @Test fun `production disables Qobuz before login or web credential lookup`() = runTest {
        assertThat(config).isSameInstanceAs(QobuzConfig.DEFAULT)
        assertThat(config.enabled).isFalse()
        assertThat(QbdlxModule.provideQobuzWebCredentials(web).fetch()).isNull()
        val login = QobuzLoginClient(http, web, config)
        var lookedUp = false
        login.fetchCreds = { lookedUp = true; null }
        assertThat(login.login("listener@example.invalid", "fixture")).isEqualTo(QobuzLoginResult.Error)
        assertThat(login.loginWithToken("fixture")).isEqualTo(QobuzLoginResult.Error)
        assertThat(lookedUp).isFalse()
    }

    @Test fun `Home and Search omit the catalog without reporting a network failure`() = runTest {
        val home = HomeDiscoveryRepositoryImpl(api)
        assertThat(home.newReleases(null)).isEmpty()
        assertThat(home.topAlbums(null)).isEmpty()
        assertThat(home.communityPlaylists(null)).isEmpty()
        assertThat(home.searchPlaylists("song", 0, 5)).isEmpty()
        assertThat(home.status.value).isNotEqualTo(QobuzDiscoveryStatus.NO_INTERNET)
        assertThat(QobuzAlbumSearchImpl(api).searchAlbums("album")).isEmpty()
        assertThat(api.search("track")).isEmpty()
        assertThat(api.searchArtists("artist")).isEmpty()
        assertThat(api.getArtistAlbums(1L)).isEmpty()
        assertThat(api.getNewestArtistAlbums(1L, 10)).isEmpty()
    }

    @Test fun `saved links cannot start a request or sign a file URL`() = runTest {
        assertThat(runCatching { api.getAlbum("album") }.exceptionOrNull()).isInstanceOf(IllegalStateException::class.java)
        assertThat(runCatching { api.getPlaylist("list") }.exceptionOrNull()).isInstanceOf(IllegalStateException::class.java)
        assertThat(runCatching { api.getFileUrl(1L, 6, "fixture") }.exceptionOrNull())
            .isInstanceOf(IllegalStateException::class.java)
        coVerify(exactly = 0) { signing.signingFor(any()) }
    }

    @Test fun `download and streaming skip this source before checking the saved account`() = runTest {
        val source = QbdlxQobuzSource(api, mockk(), mockk(), mockk(), mockk(), config)
        val track = TrackQuery(artist = "Artist", title = "Track")
        assertThat(source.isEnabled()).isFalse()
        assertThat(source.isEnabledForStreaming()).isFalse()
        assertThat(source.resolve(track)).isNull()
        assertThat(source.resolveImmediate(track)).isNull()
    }
}
