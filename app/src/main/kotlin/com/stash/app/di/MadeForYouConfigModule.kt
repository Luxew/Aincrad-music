package com.stash.app.di

import com.stash.app.BuildConfig
import com.stash.core.data.madeforyou.MadeForYouConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * "Made for you": the playlists Worker's address, from BuildConfig. Aincrad Music Foundation: empty in release, and in
 * debug unless local.properties `playlists.baseUrl` names a Worker of one's own; Stash's (playlists.stashfm.app) is
 * Stash's own service. `core:data` only sees [MadeForYouConfig].
 */
@Module
@InstallIn(SingletonComponent::class)
object MadeForYouConfigModule {
    @Provides
    @Singleton
    fun provideMadeForYouConfig(): MadeForYouConfig = MadeForYouConfig(BuildConfig.PLAYLISTS_BASE_URL)
}
