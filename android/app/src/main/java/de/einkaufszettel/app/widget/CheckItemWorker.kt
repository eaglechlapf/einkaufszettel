package de.einkaufszettel.app.widget

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import de.einkaufszettel.app.data.ApiClient
import de.einkaufszettel.app.data.ApiException
import de.einkaufszettel.app.data.SessionStore
import java.util.concurrent.TimeUnit

/**
 * Holt das Abhaken eines Artikels nach, wenn die direkte Übertragung beim Antippen im Widget
 * nicht geklappt hat (kein Empfang im Laden, Server gerade nicht erreichbar).
 *
 * Als Auftrag mit Netz-Bedingung: Er wartet, bis das Gerät wieder Netz hat, und Android gibt ihm
 * den Zugang auch dann frei, wenn es Apps im Hintergrund das Netz sperrt (strenger seit Android 15).
 * Android startet ihn nur in einem Netz, das es als Internetzugang bestätigt hat. Deshalb ist er
 * die Reserve und nicht der erste Weg: Ein Server im Heimnetz ohne Internet bliebe sonst unerreicht.
 */
class CheckItemWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val itemId = inputData.getLong(KEY_ITEM_ID, -1)
        if (itemId < 0) return Result.failure()
        // Artikelnummern gelten nur auf dem Server und für das Konto, bei dem der Artikel angetippt wurde
        val session = SessionStore(applicationContext).load()
        val api = session.api().takeIf { session.account != null && session.account == inputData.getString(KEY_ACCOUNT) }
        return when (send(applicationContext, itemId, api)) {
            Outcome.DONE -> {
                finish(applicationContext, itemId, done = true)
                Result.success()
            }
            Outcome.TRY_LATER -> if (runAttemptCount + 1 < MAX_ATTEMPTS) Result.retry() else {
                finish(applicationContext, itemId, done = false)
                Result.failure()
            }
            Outcome.REFUSED -> {
                finish(applicationContext, itemId, done = false)
                Result.failure()
            }
        }
    }

    enum class Outcome { DONE, TRY_LATER, REFUSED }

    companion object {
        private const val KEY_ITEM_ID = "itemId"
        private const val KEY_ACCOUNT = "account"
        private const val MAX_ATTEMPTS = 6

        /** Meldet dem Server, dass der Artikel erledigt ist. [api] ist null, wenn das passende Konto nicht (mehr) angemeldet ist. */
        suspend fun send(context: Context, itemId: Long, api: ApiClient?): Outcome {
            if (api == null) return Outcome.REFUSED
            return try {
                api.setChecked(itemId, true)
                Outcome.DONE
            } catch (e: ApiException) {
                Log.w("ListWidget", "Abhaken von Artikel $itemId fehlgeschlagen: ${e.message}")
                // 0 = Server nicht erreichbar. Alles andere unter 500 (abgemeldet, Artikel gelöscht) wird nicht besser.
                if (e.status == 0 || e.status >= 500) Outcome.TRY_LATER else Outcome.REFUSED
            }
        }

        /** Die Übertragung ist durch ([done]) oder aufgegeben: Der Server bestimmt wieder, was die Widgets zeigen. */
        suspend fun finish(context: Context, itemId: Long, done: Boolean) {
            if (done) {
                // Erst neu laden, dann freigeben: So taucht der Artikel nicht kurz wieder auf, falls
                // gerade noch eine ältere Antwort des Servers unterwegs ist.
                ListWidget.refreshAll(context)
                WidgetStates.settleChecked(itemId)
            } else {
                // Der Artikel erscheint wieder
                WidgetStates.settleChecked(itemId)
                ListWidget.refreshAll(context)
            }
        }

        /** @param account Server und Konto, zu denen der Artikel gehört, siehe [de.einkaufszettel.app.data.StoredSession.account] */
        fun enqueue(context: Context, itemId: Long, account: String?) {
            val request = OneTimeWorkRequestBuilder<CheckItemWorker>()
                .setInputData(workDataOf(KEY_ITEM_ID to itemId, KEY_ACCOUNT to account))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .apply {
                    // Vor Android 12 bräuchte ein vorrangiger Auftrag eine sichtbare Benachrichtigung
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    }
                }
                .build()
            // Ein zweites Antippen desselben Artikels löst keinen zweiten Auftrag aus
            WorkManager.getInstance(context).enqueueUniqueWork("widget-check-${account.hashCode()}-$itemId", ExistingWorkPolicy.KEEP, request)
        }
    }
}
