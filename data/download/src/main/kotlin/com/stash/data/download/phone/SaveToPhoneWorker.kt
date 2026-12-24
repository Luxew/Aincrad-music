package com.stash.data.download.phone

import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stash.core.data.sync.SyncNotificationManager
import com.stash.data.download.R
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The copies of "Save to phone" ([SaveToPhoneCoordinator.run]) as background work, one run at a time. More than a few
 * songs show their progress in a notification and keep the processor awake; a single one is over before that would help.
 */
@HiltWorker
class SaveToPhoneWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val coordinator: SaveToPhoneCoordinator,
    private val notifications: SyncNotificationManager,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = info(0, 0)

    override suspend fun doWork(): Result {
        val power = applicationContext.getSystemService(PowerManager::class.java)
        val awake = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aincrad:save-to-phone")?.apply { setReferenceCounted(false) }
        try {
            coordinator.run { done, total ->
                if (total >= SHOWN_FROM) {
                    if (awake?.isHeld == false) awake.acquire(AWAKE_AT_MOST_MS)
                    // Refused when the app is not on screen (Android 12+): the copy still runs, as ordinary work.
                    runCatching { setForeground(info(done, total)) }
                        .onFailure { Log.w(TAG, "the progress notification was not shown: ${it.javaClass.simpleName}") }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The phone's storage or the database didn't answer: later, waiting longer each time, or as soon as the
            // listener asks for something.
            Log.w(TAG, "the run stopped: ${e.javaClass.simpleName}")
            return Result.retry()
        } finally {
            runCatching { awake?.release() }
        }
        return Result.success()
    }

    private fun info(done: Int, total: Int): ForegroundInfo {
        val notification = notifications.buildProgressNotification(
            title = applicationContext.getString(R.string.save_to_phone_notification_title),
            text = if (total > 0) {
                applicationContext.getString(R.string.save_to_phone_notification_progress, (done + 1).coerceAtMost(total), total)
            } else {
                applicationContext.getString(R.string.save_to_phone_notification_preparing)
            },
            progress = if (total > 0) done.toFloat() / total else -1f,
            // No Cancel here: stopping also has to say the songs that wait aren't wanted now, which Settings' Cancel does.
            contentIntent = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.let {
                PendingIntent.getActivity(applicationContext, NOTIFICATION_ID, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            },
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private companion object {
        const val TAG = "SaveToPhone"
        const val NOTIFICATION_ID = 9013
        /** Runs shorter than this come and go without a notification. */
        const val SHOWN_FROM = 4
        /** A library takes a while; the lock is let go when the run ends, and never held longer than this. */
        const val AWAKE_AT_MOST_MS = 3 * 60 * 60_000L
    }
}

/** Starts [SaveToPhoneWorker]. */
@Singleton
class SaveToPhoneScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : SaveToPhoneRunner {

    /** A run in progress picks up what is asked meanwhile, and the coordinator's watcher starts another if it ended first. */
    override fun start() = enqueue(ExistingWorkPolicy.KEEP)

    override fun startNow() = enqueue(ExistingWorkPolicy.REPLACE)

    private fun enqueue(policy: ExistingWorkPolicy) {
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_NAME, policy, OneTimeWorkRequestBuilder<SaveToPhoneWorker>().build())
    }

    override fun stop() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private companion object {
        const val WORK_NAME = "save_to_phone"
    }
}
