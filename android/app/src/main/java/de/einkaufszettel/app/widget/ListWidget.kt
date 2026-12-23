package de.einkaufszettel.app.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import de.einkaufszettel.app.Catalog
import de.einkaufszettel.app.MainActivity
import de.einkaufszettel.app.R
import de.einkaufszettel.app.data.ApiClient
import de.einkaufszettel.app.data.ApiException
import de.einkaufszettel.app.data.Item
import de.einkaufszettel.app.data.SessionStore
import de.einkaufszettel.app.data.StoredSession
import de.einkaufszettel.app.data.sharedHttpClient
import android.appwidget.AppWidgetManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.glance.material3.ColorProviders
import de.einkaufszettel.app.ui.theme.DarkColors
import de.einkaufszettel.app.ui.theme.LightColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Was das Widget gerade zeigen soll. */
internal sealed interface WidgetState {
    data object NotConfigured : WidgetState
    data object LoggedOut : WidgetState
    /** [temporary]: der Server war gerade nicht erreichbar, ein späterer Versuch kann klappen. */
    data class Error(val listId: Long, val message: String, val temporary: Boolean = false) : WidgetState
    /**
     * [problem]: Grund, warum die Liste zuletzt nicht aktualisiert werden konnte.
     * [account]: Server und Konto, zu denen die Liste gehört, siehe [StoredSession.account].
     */
    @Serializable
    data class Loaded(
        val listId: Long,
        val name: String,
        val open: List<Item>,
        val done: Int,
        val problem: String? = null,
        val account: String? = null,
    ) : WidgetState
}

class ListWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        // Neuer Prozess (z. B. nach dem Einschalten): mit der zuletzt gespeicherten Liste beginnen.
        // Nur wenn es gar nichts zu zeigen gibt, wird vor dem Zeichnen geladen.
        WidgetStates.restore(context, appWidgetId)
        if (WidgetStates.flow(appWidgetId).value == null) {
            WidgetStates.reload(context, appWidgetId)
            val state = WidgetStates.flow(appWidgetId).value
            if (state is WidgetState.Error && state.temporary) WidgetRefreshWorker.enqueueIfIdle(context)
        }
        coroutineScope {
            // Sonst zuerst zeichnen, was da ist, und daneben nachladen: Das Zeichnen darf nicht am
            // Netz hängen, das Android im Hintergrund sperren kann (strenger seit Android 15).
            // Klappt das nicht, bleibt das Widget, wie es ist, und der Auftrag holt es nach, sobald
            // Netz da ist. Android zeichnet das Widget auch direkt nach dem Einschalten und im
            // Ruhezustand neu, wenn es noch gar kein Netz gibt: Das ist kein Fehler zum Anzeigen.
            launch {
                if (!WidgetStates.reloadIfStale(context, appWidgetId)) WidgetRefreshWorker.enqueueIfIdle(context)
            }
            provideContent {
                // Beobachten statt einmal lesen: Glance ruft provideGlance nicht erneut auf,
                // solange die Sitzung des Widgets noch läuft (rund 45 Sekunden).
                val state by WidgetStates.flow(appWidgetId).collectAsState()
                WidgetTheme {
                    state?.let { WidgetContent(it) }
                }
                // Merken, was zu sehen ist: refreshIfChanged vergleicht damit
                SideEffect { state?.let { WidgetPrefs.setShown(context, appWidgetId, it.hashCode()) } }
            }
        }
    }

    companion object {
        /** Alle Widgets neu laden, z. B. nach Änderungen in der App. */
        suspend fun refreshAll(context: Context) {
            widgetIds(context).forEach { refresh(context, it) }
        }

        /** Ein Widget neu laden, egal ob seine Glance-Sitzung gerade läuft oder nicht. */
        suspend fun refresh(context: Context, appWidgetId: Int) {
            try {
                WidgetStates.reload(context, appWidgetId)
                draw(context, appWidgetId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ListWidget", "Widget $appWidgetId konnte nicht aktualisiert werden", e)
            }
        }

        /**
         * Für den Hintergrund: zeichnet nur, wenn sich wirklich etwas geändert hat. Ist der Server
         * nicht erreichbar (z. B. ausser Haus), bleibt das Widget, wie es ist.
         * @return false, wenn sich ein weiterer Versuch lohnt
         */
        suspend fun refreshIfChanged(context: Context, appWidgetId: Int): Boolean {
            try {
                val state = WidgetStates.reloadQuietly(context, appWidgetId) ?: return false
                if (state.hashCode() != WidgetPrefs.shown(context, appWidgetId)) draw(context, appWidgetId)
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ListWidget", "Widget $appWidgetId konnte nicht aktualisiert werden", e)
                return false
            }
        }

        /** Alle Widgets mit dem vorhandenen Stand neu zeichnen, ohne den Server zu fragen. */
        suspend fun redrawAll(context: Context) {
            widgetIds(context).forEach { appWidgetId ->
                try {
                    draw(context, appWidgetId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("ListWidget", "Widget $appWidgetId konnte nicht neu gezeichnet werden", e)
                }
            }
        }

        fun widgetIds(context: Context): IntArray = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, ListWidgetReceiver::class.java))

        private suspend fun draw(context: Context, appWidgetId: Int) {
            ListWidget().update(context, GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId))
        }
    }
}

/** Zuletzt geladener Inhalt pro Widget. Laufende Glance-Sitzungen beobachten ihn. */
internal object WidgetStates {
    private class Entry {
        val state = MutableStateFlow<WidgetState?>(null)
        val mutex = Mutex()
        /** Zeitpunkt des letzten Ladeversuchs (Uhr seit Gerätestart), 0 = noch nie. */
        @Volatile var loadedAt = 0L
    }

    /** Im Widget abgehakte Artikel, deren Übertragung an den Server noch läuft. */
    private val pendingChecked: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    private val entries = ConcurrentHashMap<Int, Entry>()

    private fun entry(appWidgetId: Int) = entries.getOrPut(appWidgetId) { Entry() }

    fun flow(appWidgetId: Int): StateFlow<WidgetState?> = entry(appWidgetId).state

    /**
     * Holt nach einem Neustart des Prozesses die zuletzt geladene Liste aus dem Speicher, sofern sie
     * noch zur gewählten Liste und zum angemeldeten Konto passt.
     */
    suspend fun restore(context: Context, appWidgetId: Int) {
        val state = entry(appWidgetId).state
        if (state.value != null) return
        val saved = WidgetPrefs.savedList(context, appWidgetId) ?: return
        val account = SessionStore(context.applicationContext).load().account
        if (account == null || saved.account != account || saved.listId != WidgetPrefs.listId(context, appWidgetId)) return
        // Nur setzen, wenn inzwischen niemand etwas Neueres geladen hat
        state.compareAndSet(null, withoutItems(saved, pendingChecked))
    }

    /** Speichert den aktuellen Stand für [restore]. Ein vorübergehender Fehler ändert daran nichts. */
    private fun save(context: Context, appWidgetId: Int, entry: Entry) = synchronized(entry) {
        when (val state = entry.state.value) {
            null -> Unit
            is WidgetState.Loaded -> WidgetPrefs.saveList(context, appWidgetId, state.copy(problem = null))
            is WidgetState.Error -> if (!state.temporary) WidgetPrefs.saveList(context, appWidgetId, null)
            WidgetState.LoggedOut, WidgetState.NotConfigured -> WidgetPrefs.saveList(context, appWidgetId, null)
        }
    }

    /** Lädt nacheinander, damit eine ältere Antwort nie eine neuere überschreibt. */
    suspend fun reload(context: Context, appWidgetId: Int) {
        val entry = entry(appWidgetId)
        restore(context, appWidgetId)
        entry.mutex.withLock {
            val loaded = loadWithRetry(context, appWidgetId)
            entry.loadedAt = SystemClock.elapsedRealtime()
            entry.state.value = withoutItems(keepListOnFailure(entry.state.value, loaded), pendingChecked)
            save(context, appWidgetId, entry)
        }
    }

    /** Lädt einmal und ändert nichts, wenn der Server gerade nicht erreichbar ist (dann null). */
    suspend fun reloadQuietly(context: Context, appWidgetId: Int): WidgetState? {
        val entry = entry(appWidgetId)
        return entry.mutex.withLock {
            val loaded = load(context, appWidgetId)
            if (loaded is WidgetState.Error && loaded.temporary) return@withLock null
            entry.loadedAt = SystemClock.elapsedRealtime()
            withoutItems(loaded, pendingChecked).also {
                entry.state.value = it
                save(context, appWidgetId, entry)
            }
        }
    }

    /**
     * Lädt nur, wenn der Stand nicht gerade eben geladen wurde (z. B. vom Auslöser des Neuzeichnens).
     * @return false, wenn der Server nicht erreichbar war
     */
    suspend fun reloadIfStale(context: Context, appWidgetId: Int): Boolean {
        val loadedAt = entry(appWidgetId).loadedAt
        // Die Uhr beginnt beim Gerätestart: kurz danach wäre «noch nie» (0) sonst scheinbar frisch
        if (loadedAt != 0L && SystemClock.elapsedRealtime() - loadedAt <= FRESH_MS) return true
        return reloadQuietly(context, appWidgetId) != null
    }

    /**
     * Blendet einen im Widget abgehakten Artikel sofort aus. Er bleibt ausgeblendet, auch wenn
     * zwischendurch neu geladen wird, bis [settleChecked] meldet, dass die Übertragung erledigt ist.
     */
    suspend fun hideChecked(context: Context, itemId: Long) {
        pendingChecked.add(itemId)
        ListWidget.widgetIds(context).forEach { restore(context, it) }
        entries.forEach { (appWidgetId, entry) ->
            entry.state.update { it?.let { state -> withoutItems(state, pendingChecked) } }
            save(context, appWidgetId, entry)
        }
    }

    /** Die Übertragung ist durch (oder aufgegeben): Ab jetzt gilt wieder, was der Server sagt. */
    fun settleChecked(itemId: Long) {
        pendingChecked.remove(itemId)
    }

    internal fun withoutItems(state: WidgetState, hidden: Set<Long>): WidgetState {
        if (state !is WidgetState.Loaded || hidden.isEmpty()) return state
        val open = state.open.filterNot { it.id in hidden }
        return if (open.size == state.open.size) state else state.copy(open = open, done = state.done + state.open.size - open.size)
    }

    /** Ein einzelner Fehlversuch (Funkloch, Server startet gerade neu) soll nicht gleich als Fehler erscheinen. */
    private suspend fun loadWithRetry(context: Context, appWidgetId: Int): WidgetState {
        val first = load(context, appWidgetId)
        if (first !is WidgetState.Error || !first.temporary) return first
        delay(RETRY_DELAY_MS)
        return load(context, appWidgetId)
    }

    /**
     * Ist der Server gerade nicht erreichbar, bleibt die zuletzt geladene Liste stehen und
     * bekommt nur einen Hinweis. Die Fehlermeldung allein erscheint erst, wenn es nichts zu zeigen gibt.
     */
    internal fun keepListOnFailure(old: WidgetState?, new: WidgetState): WidgetState =
        if (new is WidgetState.Error && new.temporary && old is WidgetState.Loaded && old.listId == new.listId) {
            old.copy(problem = new.message)
        } else {
            new
        }

    private const val RETRY_DELAY_MS = 2_000L
    private const val FRESH_MS = 5_000L

    fun remove(appWidgetId: Int) {
        entries.remove(appWidgetId)
    }

    private suspend fun load(context: Context, appWidgetId: Int): WidgetState {
        val listId = WidgetPrefs.listId(context, appWidgetId) ?: return WidgetState.NotConfigured
        val session = SessionStore(context.applicationContext).load()
        val api = session.api() ?: return WidgetState.LoggedOut
        return try {
            val list = api.list(listId)
            WidgetState.Loaded(
                listId = list.id,
                name = list.name,
                open = list.items.filter { !it.checked },
                done = list.items.count { it.checked },
                account = session.account,
            )
        } catch (e: ApiException) {
            when (e.status) {
                401 -> WidgetState.LoggedOut
                403, 404 -> WidgetState.Error(listId, "Liste nicht mehr verfügbar")
                // der genaue Grund hilft beim Eingrenzen (kein Netz, Zeitüberschreitung, Fehler vom Server)
                0 -> WidgetState.Error(listId, e.message ?: "Server nicht erreichbar", temporary = true)
                else -> WidgetState.Error(listId, "Server meldet Fehler ${e.status}", temporary = true)
            }
        }
    }
}

/** Ab Android 12 Farben vom Hintergrundbild, sonst das Grün der App. */
private val AppWidgetColors = ColorProviders(light = LightColors, dark = DarkColors)

@Composable
internal fun WidgetTheme(content: @Composable () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) GlanceTheme(content = content)
    else GlanceTheme(colors = AppWidgetColors, content = content)
}

/** API-Client mit der gespeicherten Anmeldung der App, oder null wenn abgemeldet. */
internal suspend fun widgetApi(context: Context, http: OkHttpClient = sharedHttpClient): ApiClient? {
    return SessionStore(context.applicationContext).load().api(http)
}

internal fun StoredSession.api(http: OkHttpClient = sharedHttpClient): ApiClient? {
    if (token == null || serverUrl.isBlank()) return null
    // eigener ApiClient (Adresse und Token aus dem Speicher), aber die gemeinsame Verbindung der App
    val session = this
    return ApiClient(http).apply {
        baseUrl = session.serverUrl
        token = session.token
    }
}

private fun openAppIntent(context: Context, listId: Long?): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        if (listId != null) putExtra(MainActivity.EXTRA_LIST_ID, listId)
    }

@Composable
internal fun WidgetContent(state: WidgetState) {
    val context = androidx.glance.LocalContext.current
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(12.dp),
    ) {
        when (state) {
            WidgetState.NotConfigured -> Message("Widget gedrückt halten und «Einstellungen» wählen, um eine Liste auszuwählen.", null)
            WidgetState.LoggedOut -> Message("Bitte in der App anmelden.", openAppIntent(context, null))
            is WidgetState.Error -> {
                Header(state.listId, "Einkaufszettel", null)
                Message(state.message, openAppIntent(context, state.listId))
            }
            is WidgetState.Loaded -> {
                Header(state.listId, state.name, state.open.size)
                if (state.problem != null) {
                    Text(
                        text = "Nicht aktualisiert: ${state.problem}",
                        maxLines = 2,
                        style = TextStyle(color = GlanceTheme.colors.error, fontSize = 11.sp),
                        modifier = GlanceModifier.padding(top = 2.dp),
                    )
                }
                Spacer(GlanceModifier.height(8.dp))
                if (state.open.isEmpty()) {
                    Message(if (state.done > 0) "Alles erledigt!" else "Die Liste ist leer.", openAppIntent(context, state.listId))
                } else {
                    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                        items(state.open, itemId = { it.id }) { item -> ItemRow(item) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Header(listId: Long, name: String, open: Int?) {
    val context = androidx.glance.LocalContext.current
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold),
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(openAppIntent(context, listId))),
        )
        if (open != null) {
            Text(
                text = open.toString(),
                style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.background(GlanceTheme.colors.primaryContainer).cornerRadius(10.dp)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Spacer(GlanceModifier.width(6.dp))
        }
        Image(
            provider = ImageProvider(R.drawable.ic_widget_refresh),
            contentDescription = "Aktualisieren",
            colorFilter = androidx.glance.ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
            modifier = GlanceModifier.size(32.dp).padding(4.dp).clickable(actionRunCallback<RefreshAction>()),
        )
    }
}

@Composable
private fun Message(text: String, intent: Intent?) {
    val mod = GlanceModifier.fillMaxSize().padding(8.dp)
    Box(
        modifier = if (intent != null) mod.clickable(actionStartActivity(intent)) else mod,
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp))
    }
}

@Composable
internal fun ItemRow(item: Item) {
    Column(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(GlanceTheme.colors.surfaceVariant)
                .cornerRadius(12.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .clickable(actionRunCallback<CheckItemAction>(actionParametersOf(ItemIdKey to item.id, ListIdKey to item.listId))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(Catalog.iconRes(item.name) ?: R.drawable.ic_widget_cart),
                contentDescription = null,
                modifier = GlanceModifier.size(32.dp),
            )
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = item.name,
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                )
                if (item.spec.isNotBlank()) {
                    Text(
                        text = item.spec,
                        maxLines = 1,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                    )
                }
            }
            Image(
                provider = ImageProvider(R.drawable.ic_widget_check),
                contentDescription = "Abhaken",
                colorFilter = androidx.glance.ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(24.dp),
            )
        }
    }
}

internal val ItemIdKey = ActionParameters.Key<Long>("itemId")
internal val ListIdKey = ActionParameters.Key<Long>("listId")

/**
 * Antippen eines Artikels: als erledigt markieren. Der Artikel verschwindet sofort aus dem Widget,
 * ohne auf den Server zu warten. Klappt die Übertragung nicht gleich, holt [CheckItemWorker] sie nach.
 */
class CheckItemAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val itemId = parameters[ItemIdKey] ?: return
        WidgetStates.hideChecked(context, itemId)
        ListWidget.redrawAll(context)
        // Kurze Frist: Diese Aktion läuft in einem Broadcast, der nicht lange dauern darf
        val session = SessionStore(context.applicationContext).load()
        when (CheckItemWorker.send(context, itemId, session.api(quickHttpClient))) {
            CheckItemWorker.Outcome.DONE -> CheckItemWorker.finish(context, itemId, done = true)
            CheckItemWorker.Outcome.REFUSED -> CheckItemWorker.finish(context, itemId, done = false)
            CheckItemWorker.Outcome.TRY_LATER -> CheckItemWorker.enqueue(context, itemId, session.account)
        }
    }
}

/** Die gemeinsame Verbindung der App, aber mit kurzer Frist für die ganze Anfrage. */
private val quickHttpClient: OkHttpClient by lazy {
    sharedHttpClient.newBuilder().callTimeout(6, TimeUnit.SECONDS).build()
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        ListWidget.refreshAll(context)
    }
}

class ListWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ListWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetPollWorker.start(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetPollWorker.stop(context)
        WidgetRefreshWorker.enqueue(context) // meldet das Handy auch von den Push-Signalen ab
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach {
            WidgetPrefs.remove(context, it)
            WidgetStates.remove(it)
        }
    }
}

/** Hilfsfunktion für die Auswahl-Activity. */
internal fun isValidWidgetId(id: Int) = id != AppWidgetManager.INVALID_APPWIDGET_ID
