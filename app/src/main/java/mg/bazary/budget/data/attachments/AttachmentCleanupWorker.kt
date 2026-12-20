package mg.bazary.budget.data.attachments

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import mg.bazary.budget.BazaryApp
import java.util.concurrent.TimeUnit

/**
 * Nettoie périodiquement les pièces jointes éphémères : binaires assistant
 * supprimés à 24 h, métadonnées du chat expirées à 7 jours, médias locaux de
 * l'émetteur conservés, description Markdown toujours préservée.
 */
class AttachmentCleanupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BazaryApp ?: return Result.success()
        return try {
            app.container.attachmentManager.purgeExpired()
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Nettoyage des pièces jointes impossible : ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "AttachmentCleanup"
        private const val WORK_NAME = "attachment_cleanup"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AttachmentCleanupWorker>(8, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
