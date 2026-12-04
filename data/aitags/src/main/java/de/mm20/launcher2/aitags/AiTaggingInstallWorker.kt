package de.mm20.launcher2.aitags

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

/**
 * Tags apps installed since the last successful scan. Never retries: a failure is logged and the
 * next manual run picks the app up.
 */
class AiTaggingInstallWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {

    private val repository: AiTaggingRepository by inject()

    override suspend fun doWork(): Result {
        return try {
            repository.runOnInstall()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "On-install tagging failed")
            Result.success()
        }
    }

    companion object {
        private const val TAG = "AiTaggingInstallWorker"
        private const val WORK_NAME = "ai_tagging_install"

        fun enqueue(context: Context, delaySeconds: Int) {
            val request = OneTimeWorkRequestBuilder<AiTaggingInstallWorker>()
                .setInitialDelay(delaySeconds.toLong(), TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
