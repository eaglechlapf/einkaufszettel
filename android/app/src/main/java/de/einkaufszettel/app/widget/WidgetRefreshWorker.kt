package de.einkaufszettel.app.widget

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.einkaufszettel.app.push.PushSetup
import java.util.concurrent.TimeUnit

/**
 * Lädt die Widgets sofort neu, wenn die App nicht (mehr) sichtbar ist: nach einem Push-Signal, beim
 * Verlassen der App und wenn das Widget beim Neuzeichnen kein Netz hatte (z. B. nach dem Einschalten).
 * Android kann Apps im Hintergrund das Netz sperren, für einen solchen Auftrag mit Netz-Bedingung
 * gibt es den Zugang frei.
 */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val loaded = ListWidget.widgetIds(applicationContext)
            .map { ListWidget.refreshIfChanged(applicationContext, it) }
            .all { it }
        PushSetup.sync(applicationContext)
        return if (loaded || runAttemptCount >= MAX_RETRIES) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "widget-refresh"
        private const val MAX_RETRIES = 3

        // Anhängen: ein Signal, das während des Ladens eintrifft, darf nicht verloren gehen
        fun enqueue(context: Context) = enqueue(context, ExistingWorkPolicy.APPEND_OR_REPLACE)

        /** Nur wenn nicht schon ein Auftrag wartet: ohne Netz sollen sich keine ansammeln. */
        fun enqueueIfIdle(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .apply {
                    // Vor Android 12 bräuchte ein vorrangiger Auftrag eine sichtbare Benachrichtigung
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    }
                }
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }
    }
}
