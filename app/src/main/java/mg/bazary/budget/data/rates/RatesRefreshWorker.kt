package mg.bazary.budget.data.rates

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import mg.bazary.budget.BazaryApp
import java.util.concurrent.TimeUnit

/** Actualise les taux de change une fois par jour, même app fermée. */
class RatesRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BazaryApp ?: return Result.success()
        app.container.exchangeRateService.refresh()
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "rates_refresh"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RatesRefreshWorker>(24, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
