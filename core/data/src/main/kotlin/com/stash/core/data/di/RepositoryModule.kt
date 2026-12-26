package com.stash.core.data.di

import com.stash.core.data.audio.FFmpegBridge
import com.stash.core.data.audio.FFmpegBridgeImpl
import com.stash.core.data.lastfm.EncryptedLastFmUserKeyStore
import com.stash.core.data.lastfm.LastFmUserKeyStore
import com.stash.core.data.lastfm.ScrobbleRetryScheduler
import com.stash.core.data.lastfm.WorkManagerScrobbleRetryScheduler
import com.stash.core.data.prefs.AutoplayRadioPreference
import com.stash.core.data.prefs.AutoplayRadioPreferencesManager
import com.stash.core.data.prefs.CrossfadePreference
import com.stash.core.data.prefs.CrossfadePreferencesManager
import com.stash.core.data.prefs.HiResOutputPreference
import com.stash.core.data.prefs.HiResOutputPreferencesManager
import com.stash.core.data.prefs.RadioEnginePreference
import com.stash.core.data.prefs.RadioEnginePreferencesManager
import com.stash.core.data.prefs.StoragePreference
import com.stash.core.data.radio.LastFmRadioEngine
import com.stash.core.data.radio.RadioEngine
import com.stash.core.data.prefs.StoragePreferencesManager
import com.stash.core.data.prefs.ThemePreference
import com.stash.core.data.prefs.ThemePreferencesManager
import com.stash.core.data.prefs.TuningPreference
import com.stash.core.data.prefs.TuningPreferencesManager
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.repository.MusicRepositoryImpl
import com.stash.core.data.youtube.OkHttpPingSubmitter
import com.stash.core.data.youtube.PingSubmitter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import javax.inject.Singleton

/**
 * Hilt module that binds abstractions defined in `:core:data` to their
 * concrete implementations in the same module.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindMusicRepository(impl: MusicRepositoryImpl): MusicRepository

    /** The Last.fm scrobble retry: WorkManager, waiting for a connection (LastFmScrobbleWorker). */
    @Binds
    @Singleton
    abstract fun bindScrobbleRetryScheduler(impl: WorkManagerScrobbleRetryScheduler): ScrobbleRetryScheduler

    @Binds
    @Singleton
    abstract fun bindLastFmUserKeyStore(impl: EncryptedLastFmUserKeyStore): LastFmUserKeyStore

    @Binds
    @Singleton
    abstract fun bindThemePreference(impl: ThemePreferencesManager): ThemePreference

    @Binds
    @Singleton
    abstract fun bindStoragePreference(impl: StoragePreferencesManager): StoragePreference

    @Binds
    @Singleton
    abstract fun bindPhoneCopyPreference(impl: com.stash.core.data.prefs.PhoneCopyPreferencesManager): com.stash.core.data.prefs.PhoneCopyPreference

    @Binds
    @Singleton
    abstract fun bindCrossfadePreference(impl: CrossfadePreferencesManager): CrossfadePreference

    @Binds
    @Singleton
    abstract fun bindHiResOutputPreference(impl: HiResOutputPreferencesManager): HiResOutputPreference

    @Binds
    @Singleton
    abstract fun bindTuningPreference(impl: TuningPreferencesManager): TuningPreference

    @Binds
    @Singleton
    abstract fun bindAutoplayRadioPreference(impl: AutoplayRadioPreferencesManager): AutoplayRadioPreference

    @Binds
    @Singleton
    abstract fun bindRadioEnginePreference(impl: RadioEnginePreferencesManager): RadioEnginePreference

    @Binds
    @Singleton
    abstract fun bindRadioDepthPreference(impl: RadioEnginePreferencesManager): com.stash.core.data.prefs.RadioDepthPreference

    /** The app's own engine is always in the graph: it is what [RadioEngines.active] falls back to first. */
    @Binds
    @IntoSet
    abstract fun bindSmartRadioEngine(impl: com.stash.core.data.smartmix.SmartRadioEngine): RadioEngine

    /** The one before it, kept until the new one has proved itself. */
    @Binds
    @IntoSet
    abstract fun bindStashRadioEngine(impl: com.stash.core.data.radio.v2.StashRadioEngine): RadioEngine

    @Binds
    @IntoSet
    abstract fun bindYouTubeMusicCandidates(impl: com.stash.core.data.smartmix.YouTubeMusicCandidates): com.stash.core.data.smartmix.CandidateProvider

    @Binds
    @IntoSet
    abstract fun bindListenBrainzCandidates(impl: com.stash.core.data.smartmix.ListenBrainzCandidates): com.stash.core.data.smartmix.CandidateProvider

    @Binds
    @IntoSet
    abstract fun bindListenBrainzTags(impl: com.stash.core.data.smartmix.ListenBrainzCandidates): com.stash.core.data.smartmix.TagSource

    @Binds
    @IntoSet
    abstract fun bindMusicBrainzTags(impl: com.stash.core.data.smartmix.MusicBrainzTagged): com.stash.core.data.smartmix.TagSource

    @Binds
    abstract fun bindNewSongs(impl: com.stash.core.data.smartmix.SourceNewSongs): com.stash.core.data.smartmix.NewSongs

    /** Settings › Sources: every client of an outside source asks it first. */
    @Binds
    abstract fun bindSourceSwitches(impl: com.stash.core.data.prefs.SourcesPreference): com.stash.core.data.source.SourceSwitches

    /** Stash Classic (v1), kept for anyone who prefers it, and the fallback when v2 finds nothing. */
    @Binds
    @IntoSet
    abstract fun bindLastFmRadioEngine(impl: LastFmRadioEngine): RadioEngine

    /**
     * Declares the radio engines as a possibly-empty set on top of the Stash engine bound
     * below, so a build that drops the module contributing [RadioEngine] (the YouTube
     * Music extension) still assembles its graph.
     */
    @Multibinds
    abstract fun radioEngines(): Set<RadioEngine>

    @Binds
    @Singleton
    abstract fun bindHeadphonePreference(impl: com.stash.core.data.prefs.HeadphonePreferencesManager): com.stash.core.data.prefs.HeadphonePreference

    @Binds
    @Singleton
    abstract fun bindRecordInMixesPreference(impl: com.stash.core.data.prefs.RecordInMixesPreferencesManager): com.stash.core.data.prefs.RecordInMixesPreference

    @Binds
    @Singleton
    abstract fun bindRecordMixTaste(impl: com.stash.core.data.record.RoomRecordMixTaste): com.stash.core.data.record.RecordMixTaste

    @Binds
    @Singleton
    abstract fun bindPingSubmitter(impl: OkHttpPingSubmitter): PingSubmitter

    @Binds
    @Singleton
    abstract fun bindFFmpegBridge(impl: FFmpegBridgeImpl): FFmpegBridge
}
