package app.nastolki.prototype.data.cloud

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nastolki.prototype.data.catalog.CatalogStore
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

private const val WORK_NAME = "nastolki-send-owned-edits"
private const val MAX_ATTEMPTS = 4 // initial try + three retries
private const val EDIT_DEBOUNCE_SECONDS = 3L

/** Call after a committed local edit, not on app startup; this does not poll the cloud. */
internal fun scheduleCatalogCloudPush(context: Context) {
    val spec = OneTimeWorkRequestBuilder<CatalogCloudPushWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setInitialDelay(EDIT_DEBOUNCE_SECONDS, TimeUnit.SECONDS)
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
        .build()
    WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, spec)
}

internal enum class CloudPushOutcome { SENT, RETRY, STOP }

internal suspend fun runCatalogCloudPush(attempt: Int, sync: suspend () -> CloudSyncCount): CloudPushOutcome {
    return try {
        sync()
        CloudPushOutcome.SENT
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: CloudError) {
        val temporary = e.status == 0 || e.status in 500..599
        if (temporary && attempt < MAX_ATTEMPTS - 1) CloudPushOutcome.RETRY else CloudPushOutcome.STOP
    } catch (_: Exception) {
        CloudPushOutcome.STOP
    }
}

internal class CatalogCloudPushWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when (runCatalogCloudPush(runAttemptCount) {
        CatalogStore.open(applicationContext).cloud.syncPendingOwned()
    }) {
        CloudPushOutcome.SENT -> Result.success()
        CloudPushOutcome.RETRY -> Result.retry()
        CloudPushOutcome.STOP -> Result.failure()
    }
}
