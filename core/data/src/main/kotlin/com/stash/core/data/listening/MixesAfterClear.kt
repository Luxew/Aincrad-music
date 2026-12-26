package com.stash.core.data.listening

import android.content.Context
import com.stash.core.data.prefs.StashMixPreference
import com.stash.core.data.smartmix.SmartMixWorker
import com.stash.core.data.sync.workers.StashMixRefreshWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * The mixes once history was cleared: they were made from listens that are gone, so they are made again from what is
 * left: the Mix Builder's as soon as the phone is online ([StashMixRefreshWorker.enqueueOneTime]: asking twice makes them
 * once), and the phone's own now ([SmartMixWorker.remakeAll], which also forgets the earlier makings of each). The first
 * wait for the mixes to be switched on; the second don't, since what was made from the cleared listens must go either way.
 *
 * [enabled], [enqueue] and [forget] are functions so the rule can be tested without WorkManager.
 */
class MixesAfterClear internal constructor(
    private val enabled: suspend () -> Boolean,
    private val enqueue: () -> Unit,
    private val forget: () -> Unit = {},
) {
    @Inject
    constructor(@ApplicationContext context: Context, preference: StashMixPreference) :
        this(preference::current, { StashMixRefreshWorker.enqueueOneTime(context) }, { SmartMixWorker.remakeAll(context) })

    suspend fun remake() {
        forget()
        if (enabled()) enqueue()
    }
}
