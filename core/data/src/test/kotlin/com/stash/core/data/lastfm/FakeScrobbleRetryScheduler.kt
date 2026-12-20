package com.stash.core.data.lastfm

/** Counts what [LastFmScrobbler] asked WorkManager for, without WorkManager. */
internal class FakeScrobbleRetryScheduler : ScrobbleRetryScheduler {
    var scheduled = 0
        private set

    override fun schedule() {
        scheduled++
    }
}
