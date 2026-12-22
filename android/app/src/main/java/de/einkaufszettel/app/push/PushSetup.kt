package de.einkaufszettel.app.push

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import de.einkaufszettel.app.data.ApiException
import de.einkaufszettel.app.data.AppJson
import de.einkaufszettel.app.data.PushConfig
import de.einkaufszettel.app.widget.ListWidget
import de.einkaufszettel.app.widget.widgetApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Meldet dieses Handy beim eigenen Server für Push-Signale an, solange ein Widget platziert ist.
 * Ohne Widget oder ohne Firebase auf dem Server passiert nichts, auch keine Anmeldung bei Google.
 */
object PushSetup {
    private const val FILE = "push"
    private const val CONFIG = "config"
    private const val SESSION = "session"
    private const val NEXT_SYNC = "next_sync"
    private const val FID = "fid"
    private const val UPLOAD = "upload"

    private const val RENEW_MS = 24 * 60 * 60_000L
    private const val RETRY_MS = 60 * 60_000L
    private const val REGISTER_TIMEOUT_MS = 30_000L

    private val mutex = Mutex()

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Beim Start des Prozesses: ein Signal kann ihn geweckt haben, dann muss Firebase bereit sein. */
    fun restore(context: Context) {
        val json = prefs(context).getString(CONFIG, null) ?: return
        runCatching { connect(context, AppJson.decodeFromString(PushConfig.serializer(), json)) }
            .onFailure { Log.w("PushSetup", "Firebase konnte nicht gestartet werden", it) }
    }

    /** Google hat das Handy angemeldet: beim nächsten [sync] erfährt es der eigene Server. */
    fun onRegistered(context: Context, fid: String) =
        prefs(context).edit().putString(FID, fid).putBoolean(UPLOAD, true).apply()

    /**
     * Gleicht die Anmeldung ab, höchstens einmal am Tag oder nach einer neuen Anmeldung in der App.
     * [appStart]: auch nachsehen, ob der Server inzwischen für Push eingerichtet wurde.
     */
    suspend fun sync(context: Context, appStart: Boolean = false) = mutex.withLock {
        val prefs = prefs(context)
        val api = widgetApi(context) ?: return@withLock
        // Nur ein Kennzeichen, der Sitzungs-Token selbst wird hier nicht noch einmal gespeichert
        val session = "${api.baseUrl} ${api.token}".hashCode()
        val known = prefs.contains(SESSION) && prefs.getInt(SESSION, 0) == session
        try {
            if (ListWidget.widgetIds(context).isEmpty()) {
                if (known) api.unregisterPush()
                prefs.edit().clear().apply()
                return@withLock
            }
            val due = !known || System.currentTimeMillis() >= prefs.getLong(NEXT_SYNC, 0) || (appStart && !prefs.contains(FID))
            if (due) {
                // Zuerst den nächsten Versuch merken, damit ein Fehler (z. B. ohne Google-Dienste) nicht dauernd wiederholt wird
                prefs.edit().putInt(SESSION, session).putLong(NEXT_SYNC, System.currentTimeMillis() + RETRY_MS).apply()
                val config = api.pushConfig()
                if (!config.enabled) return@withLock
                connect(context, config)
                prefs.edit().putString(CONFIG, AppJson.encodeToString(PushConfig.serializer(), config)).apply()
                register() // die Antwort kommt über onRegistered
                prefs.edit().putLong(NEXT_SYNC, System.currentTimeMillis() + RENEW_MS).apply()
            }
            val fid = prefs.getString(FID, null)
            if (fid != null && prefs.getBoolean(UPLOAD, false)) {
                api.registerPush(fid)
                prefs.edit().putBoolean(UPLOAD, false).apply()
            }
        } catch (e: ApiException) {
            // 404: der Server kennt Push noch nicht
            if (e.status != 404) Log.w("PushSetup", "Push-Anmeldung fehlgeschlagen", e)
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            Log.w("PushSetup", "Google antwortet nicht", e)
        } catch (e: Exception) {
            Log.w("PushSetup", "Push ist auf diesem Handy nicht verfügbar", e)
        }
    }

    private fun connect(context: Context, config: PushConfig) {
        val options = FirebaseOptions.Builder()
            .setProjectId(config.projectId)
            .setGcmSenderId(config.senderId)
            .setApplicationId(config.appId)
            .setApiKey(config.apiKey)
            .build()
        val app = context.applicationContext
        val current = FirebaseApp.getApps(app).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        if (current?.options == options) return
        current?.delete()
        FirebaseApp.initializeApp(app, options)
    }

    private suspend fun register(): Unit = withTimeout(REGISTER_TIMEOUT_MS) {
        suspendCancellableCoroutine<Unit> { cont ->
            FirebaseMessaging.getInstance().register()
                .addOnSuccessListener { cont.resume(Unit) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
    }
}
