package com.stash.data.download.lossless.qbdlx.di

import com.stash.core.data.discography.DiscographySupplement
import com.stash.core.data.discography.QobuzAlbumFetcher
import com.stash.core.data.discovery.HomeDiscoveryRepository
import com.stash.core.data.discovery.QobuzAlbumSearch
import com.stash.data.download.lossless.qbdlx.HomeDiscoveryRepositoryImpl
import com.stash.data.download.lossless.qbdlx.QobuzAlbumSearchImpl
import com.stash.data.download.lossless.LosslessSource
import com.stash.data.download.lossless.qbdlx.QbdlxCredentialStore
import com.stash.data.download.lossless.qbdlx.QbdlxQobuzSource
import com.stash.data.download.lossless.qbdlx.QbdlxSigner
import com.stash.data.download.lossless.qbdlx.QbdlxSigningResolver
import com.stash.data.download.lossless.qbdlx.QobuzAlbumFetcherImpl
import com.stash.data.download.lossless.qbdlx.QobuzConfig
import com.stash.data.download.lossless.qbdlx.QobuzDiscographyProvider
import com.stash.data.download.lossless.qbdlx.QobuzWebCredentials
import com.stash.data.download.lossless.qbdlx.QobuzWebCredentialsClient
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

/**
 * Hilt wiring for the qbdlx direct-Qobuz lossless source.
 *
 * Binds [QbdlxQobuzSource] into the `Set<LosslessSource>` multibinding so
 * [com.stash.data.download.lossless.LosslessSourceRegistry] picks it up
 * alongside the other registered sources. [QobuzConfig] disables the source
 * and its clients, including the catalog used outside the source registry.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class QbdlxModule {

    @Binds
    @IntoSet
    abstract fun bindQbdlxAsLosslessSource(impl: QbdlxQobuzSource): LosslessSource

    @Binds
    abstract fun bindDiscographySupplement(impl: QobuzDiscographyProvider): DiscographySupplement

    @Binds
    abstract fun bindQobuzAlbumFetcher(impl: QobuzAlbumFetcherImpl): QobuzAlbumFetcher

    @Binds
    @Singleton
    abstract fun bindHomeDiscoveryRepository(impl: HomeDiscoveryRepositoryImpl): HomeDiscoveryRepository

    @Binds
    abstract fun bindQobuzAlbumSearch(impl: QobuzAlbumSearchImpl): QobuzAlbumSearch

    /**
     * The credential store IS the signing authority — the connected account's
     * app_id and matching secret are stored with its token.
     */
    @Binds
    @Singleton
    abstract fun bindQbdlxSigningResolver(impl: QbdlxCredentialStore): QbdlxSigningResolver

    companion object {
        @Provides
        @Singleton
        fun provideQobuzConfig(): QobuzConfig = QobuzConfig.DEFAULT

        // Stateless: the app_secret is chosen PER REQUEST by the resolver, because
        // it belongs to the connected account, not to the app — a bundled secret
        // would sign a mismatched token wrong and silently serve previews.
        @Provides
        @Singleton
        fun provideQbdlxSigner(): QbdlxSigner = QbdlxSigner()

        /**
         * The live Qobuz web-creds scrape, as the narrow seam
         * [QbdlxCredentialStore] depends on. @Provides, not @Binds:
         * [QobuzWebCredentialsClient] does not implement [QobuzWebCredentials].
         */
        @Provides
        @Singleton
        fun provideQobuzWebCredentials(c: QobuzWebCredentialsClient): QobuzWebCredentials =
            QobuzWebCredentials(c::fetch)
    }
}
