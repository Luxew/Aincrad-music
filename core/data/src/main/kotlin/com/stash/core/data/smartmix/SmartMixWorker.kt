package com.stash.core.data.smartmix

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.stash.core.data.sync.enqueueUniquePeriodicWorkReviving
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Renews the mixes that are kept ([MixRepository]). Once a day it makes the ones whose time has come: Discover Mix every
 * day, the others in a new week. It needs no connection: without one it waits a few days for it, and then makes them from
 * what is on the phone.
 */
@HiltWorker
class SmartMixWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val mixes: MixRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (inputData.getBoolean(REMAKE, false)) mixes.remakeAll()
        val asked = inputData.getString(MIX)?.let { MixKey.parse(it) ?: return Result.failure() }
        if (asked != null) return if (mixes.renew(asked)) Result.success() else Result.failure()
        mixes.renewDue()
        return Result.success()
    }

    companion object {
        const val DAILY = "aincrad_smart_mixes"
        const val NOW = "aincrad_smart_mixes_now"
        private const val MIX = "mix"
        private const val REMAKE = "remake"

        suspend fun schedulePeriodic(context: Context) {
            val work = PeriodicWorkRequestBuilder<SmartMixWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWorkReviving(DAILY, ExistingPeriodicWorkPolicy.UPDATE, work)
        }

        /** Makes the ones that are due now: the app opened, or a sync brought songs. Nothing when none is. */
        fun renewDue(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<SmartMixWorker>().build())
        }

        /** Forgets what was made and makes it all again: some history was cleared. */
        fun remakeAll(context: Context) {
            val work = OneTimeWorkRequestBuilder<SmartMixWorker>().setInputData(workDataOf(REMAKE to true)).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, work)
        }

        /** Makes [key] again and waits for it: whether there was enough to make it. It goes on if the caller goes away. */
        suspend fun renew(context: Context, key: MixKey): Boolean {
            val work = OneTimeWorkRequestBuilder<SmartMixWorker>().setInputData(workDataOf(MIX to key.toString())).build()
            val manager = WorkManager.getInstance(context)
            manager.enqueueUniqueWork("${NOW}_$key", ExistingWorkPolicy.REPLACE, work)
            return manager.getWorkInfoByIdFlow(work.id).filterNotNull().first { it.state.isFinished }.state == WorkInfo.State.SUCCEEDED
        }

        /** Stops the daily renewal: the mixes were switched off. */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).run { cancelUniqueWork(DAILY); cancelUniqueWork(NOW) }
        }
    }
}
