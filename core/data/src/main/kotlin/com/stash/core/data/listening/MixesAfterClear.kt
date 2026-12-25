package com.stash.core.data.listening

import android.content.Context
import com.stash.core.data.prefs.StashMixPreference
import com.stash.core.data.sync.workers.StashMixRefreshWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * The mixes once history was cleared: they were made from listens that are gone, so they are made again from what is
 * left, as soon as the phone is online ([StashMixRefreshWorker.enqueueOneTime]: asking twice makes them once). Nothing
 * with the mixes switched off.
 *
 * [enabled] and [enqueue] are functions so the rule can be tested without WorkManager.
 */
class MixesAfterClear internal constructor(
    private val enabled: suspend () -> Boolean,
    private val enqueue: () -> Unit,
) {
    @Inject
    constructor(@ApplicationContext context: Context, preference: StashMixPreference) :
        this(preference::current, { StashMixRefreshWorker.enqueueOneTime(context) })

    suspend fun remake() {
        if (enabled()) enqueue()
    }
}
