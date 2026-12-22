package de.einkaufszettel.app.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.einkaufszettel.app.push.PushSetup
import java.util.concurrent.TimeUnit

/**
 * Fragt den Server auch bei geschlossener App regelmässig ab, damit Änderungen von anderen
 * oder von der Website bald im Widget stehen. Das ist die Absicherung, falls kein Push-Signal
 * kommt (nicht eingerichtet, von Google verzögert oder ein Handy ohne Google-Dienste). Periodische Aufträge erlaubt Android nur alle
 * 15 Minuten, darum plant jeder Durchlauf den nächsten. Ist das Handy im Ruhezustand, holt
 * Android den Durchlauf nach, sobald es wieder benutzt wird.
 */
class WidgetPollWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ids = ListWidget.widgetIds(applicationContext)
        if (ids.isEmpty()) return Result.success()
        try {
            ids.forEach { ListWidget.refreshIfChanged(applicationContext, it) }
            PushSetup.sync(applicationContext)
        } finally {
            // Bei Abbruch (z. B. Netz weg) startet WorkManager diesen Durchlauf selbst neu
            if (!isStopped) enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "widget-poll"
        private const val INTERVAL_MINUTES = 5L

        /** Startet die Abfrage, falls sie nicht schon läuft oder geplant ist. */
        fun start(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<WidgetPollWorker>()
                .setInitialDelay(INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }
    }
}
