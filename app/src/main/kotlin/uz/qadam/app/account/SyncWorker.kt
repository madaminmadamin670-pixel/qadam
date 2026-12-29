package uz.qadam.app.account

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import uz.qadam.app.graph
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.Problem
import uz.qadam.core.sync.ConflictException

/** Copies changes to the cloud when there is a connection. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        applicationContext.graph.people.sync()
        Result.success()
    } catch (e: CloudException) {
        val passes = e.problem == Problem.NETWORK || e.problem == Problem.SERVER || e.problem == Problem.TOO_MANY_TRIES
        if (passes && runAttemptCount < ATTEMPTS) Result.retry() else Result.failure()
    } catch (e: ConflictException) {
        // Another phone keeps writing at this very moment.
        Result.retry()
    }

    companion object {
        private const val REGULAR = "sync"
        private const val ONCE = "sync-now"
        private const val ATTEMPTS = 5
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun start(context: Context) {
            if (!context.graph.people.online) return
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                REGULAR,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS).setConstraints(online).build(),
            )
        }

        fun soon(context: Context) {
            val people = context.graph.people
            if (!people.online || people.session.value == null) return
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONCE,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SyncWorker>()
                    .setConstraints(online)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build(),
            )
        }

        fun stop(context: Context) {
            if (!context.graph.people.online) return
            WorkManager.getInstance(context).apply {
                cancelUniqueWork(REGULAR)
                cancelUniqueWork(ONCE)
            }
        }
    }
}
