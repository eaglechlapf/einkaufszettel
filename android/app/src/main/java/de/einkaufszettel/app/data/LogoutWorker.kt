package de.einkaufszettel.app.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Holt das Abmelden beim Server nach, wenn er gerade nicht erreichbar war. Sonst bliebe die Sitzung
 * dort bis zu 90 Tage gültig. Die App selbst ist zu diesem Zeitpunkt schon abgemeldet.
 */
class LogoutWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val api = ApiClient().apply {
            baseUrl = inputData.getString(KEY_URL) ?: return Result.failure()
            token = inputData.getString(KEY_TOKEN) ?: return Result.failure()
        }
        return try {
            api.logout()
            Result.success()
        } catch (e: ApiException) {
            when {
                e.status in 400..499 && e.status != 429 -> Result.success() // 401: die Sitzung ist schon beendet
                runAttemptCount + 1 < MAX_ATTEMPTS -> Result.retry()
                else -> Result.failure()
            }
        }
    }

    companion object {
        private const val KEY_URL = "url"
        private const val KEY_TOKEN = "token"
        /** Mit wachsendem Abstand (1, 2, 4 … Minuten, höchstens 5 Stunden) rund zwei Tage lang */
        private const val MAX_ATTEMPTS = 18

        fun enqueue(context: Context, serverUrl: String, token: String) {
            val request = OneTimeWorkRequestBuilder<LogoutWorker>()
                .setInputData(workDataOf(KEY_URL to serverUrl, KEY_TOKEN to token))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            // Mehrere Abmeldungen hintereinander: jede Sitzung bekommt ihren eigenen Auftrag
            WorkManager.getInstance(context).enqueueUniqueWork("logout-${token.hashCode()}", ExistingWorkPolicy.KEEP, request)
        }
    }
}
