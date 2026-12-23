package de.einkaufszettel.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.einkaufszettel.app.EinkaufszettelApp
import de.einkaufszettel.app.BuildConfig
import de.einkaufszettel.app.data.ApiException
import de.einkaufszettel.app.data.AppRelease
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import de.einkaufszettel.app.data.AppJson
import de.einkaufszettel.app.data.Invitation
import de.einkaufszettel.app.data.Item
import de.einkaufszettel.app.data.LiveUpdates
import de.einkaufszettel.app.data.LocalNetworkPermission
import de.einkaufszettel.app.data.LogoutWorker
import de.einkaufszettel.app.data.PendingInvitation
import de.einkaufszettel.app.data.ShoppingList
import de.einkaufszettel.app.data.User
import de.einkaufszettel.app.data.isUpdateOfThisApp
import de.einkaufszettel.app.data.normalizeServerUrl
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import de.einkaufszettel.app.push.PushSetup
import de.einkaufszettel.app.widget.ListWidget
import de.einkaufszettel.app.widget.WidgetRefreshWorker
import java.time.Instant

/** Zustand des Update-Hinweises */
data class UpdateUi(
    val release: AppRelease? = null,
    val dismissed: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
) {
    val newVersion: String? get() = release?.version?.takeIf { release.available && isNewer(it, BuildConfig.VERSION_NAME) }
    val showBanner: Boolean get() = newVersion != null && !dismissed
}

/** true, wenn [candidate] (z. B. "1.10.0") neuer ist als [current] */
fun isNewer(candidate: String, current: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").split('.').map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    val a = parts(candidate)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

sealed interface AuthState {
    data object Loading : AuthState
    data class LoggedOut(val serverUrl: String) : AuthState
    data class LoggedIn(val user: User) : AuthState
}

sealed interface Screen {
    data object Lists : Screen
    data class ListDetail(val listId: Long) : Screen
    data object Invitations : Screen
    data object Account : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val container = app as EinkaufszettelApp
    private val api = container.api
    private val store = container.sessionStore
    private val live = LiveUpdates(api, viewModelScope)

    private val _auth = MutableStateFlow<AuthState>(AuthState.Loading)
    val auth: StateFlow<AuthState> = _auth.asStateFlow()

    private val _stack = MutableStateFlow<List<Screen>>(listOf(Screen.Lists))
    val stack: StateFlow<List<Screen>> = _stack.asStateFlow()

    private val _lists = MutableStateFlow<List<ShoppingList>>(emptyList())
    val lists: StateFlow<List<ShoppingList>> = _lists.asStateFlow()

    private val _current = MutableStateFlow<ShoppingList?>(null)
    val current: StateFlow<ShoppingList?> = _current.asStateFlow()

    private val _invitations = MutableStateFlow<List<Invitation>>(emptyList())
    val invitations: StateFlow<List<Invitation>> = _invitations.asStateFlow()

    private val _pending = MutableStateFlow<List<PendingInvitation>>(emptyList())
    val pending: StateFlow<List<PendingInvitation>> = _pending.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    val serverUrl: String get() = api.baseUrl

    /** Design: "system", "light" or "dark" */
    val themeMode: StateFlow<String> = store.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, "system")

    fun setThemeMode(mode: String) {
        viewModelScope.launch { store.setThemeMode(mode) }
    }

    init {
        viewModelScope.launch {
            val s = store.load()
            api.baseUrl = s.serverUrl
            api.token = s.token
            val user = s.userJson?.let { runCatching { AppJson.decodeFromString(User.serializer(), it) }.getOrNull() }
            if (s.token != null && user != null) {
                _auth.value = AuthState.LoggedIn(user)
                onLoggedIn()
            } else {
                _auth.value = AuthState.LoggedOut(s.serverUrl)
            }
        }
        viewModelScope.launch {
            live.events.collect { ev ->
                when (ev.type) {
                    "unauthorized" -> sessionExpired()
                    "invitations" -> refreshInvitations()
                    "lists" -> { refreshLists(); currentId()?.let { refreshCurrent(it) } }
                    "list" -> {
                        refreshLists()
                        touchWidgets()
                        if (ev.listId != null && ev.listId == currentId()) refreshCurrent(ev.listId)
                    }
                    "resync" -> refreshAll()
                }
            }
        }
    }

    private fun currentId(): Long? = (_stack.value.lastOrNull() as? Screen.ListDetail)?.listId

    // ---------- App-Updates ----------
    private val _update = MutableStateFlow(UpdateUi())
    val update: StateFlow<UpdateUi> = _update.asStateFlow()
    val appVersion: String = BuildConfig.VERSION_NAME

    fun checkForUpdate(manual: Boolean = false) = viewModelScope.launch {
        try {
            val r = api.latestApp()
            _update.update { it.copy(release = r, dismissed = if (manual) false else it.dismissed) }
            if (manual) {
                _messages.tryEmit(
                    when {
                        !r.enabled -> "Update-Prüfung ist auf dem Server nicht eingerichtet"
                        _update.value.newVersion != null -> "Version ${_update.value.newVersion} ist verfügbar"
                        else -> "Du hast die neueste Version"
                    }
                )
            }
        } catch (e: ApiException) {
            if (manual) _messages.tryEmit(e.message ?: "Update-Prüfung fehlgeschlagen")
        }
    }

    fun dismissUpdate() = _update.update { it.copy(dismissed = true) }

    fun installUpdate() {
        if (_update.value.downloading) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            _update.update { it.copy(downloading = true, progress = 0f) }
            try {
                val file = File(File(app.cacheDir, "updates"), "einkaufszettel.apk")
                api.downloadApk(file) { p -> _update.update { it.copy(progress = p) } }
                if (!isUpdateOfThisApp(app, file)) {
                    file.delete()
                    _messages.tryEmit("Die geladene Datei ist kein echtes Update dieser App und wurde gelöscht")
                    return@launch
                }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
                val intent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(intent)
            } catch (e: ApiException) {
                _messages.tryEmit(e.message ?: "Download fehlgeschlagen")
            } catch (e: Exception) {
                _messages.tryEmit("Installation konnte nicht gestartet werden")
            } finally {
                _update.update { it.copy(downloading = false) }
            }
        }
    }

    // ---------- Home-Screen-Widget ----------
    private var widgetJob: Job? = null

    /** Widgets nach einer Änderung neu laden (gebündelt, damit schnelle Klicks nicht jedes Mal laden). */
    private fun touchWidgets() {
        widgetJob?.cancel()
        widgetJob = viewModelScope.launch {
            delay(800)
            ListWidget.refreshAll(getApplication())
        }
    }

    private var pendingListId: Long? = null

    /** Vom Widget aus geöffnet: direkt die Liste zeigen. */
    fun openFromWidget(listId: Long) {
        if (_auth.value is AuthState.LoggedIn) {
            _stack.value = listOf(Screen.Lists)
            open(Screen.ListDetail(listId))
        } else {
            pendingListId = listId
        }
    }

    // ---------- Erlaubnis für das Heimnetz (ab Android 17) ----------
    private val _askLocalNetwork = MutableStateFlow(false)
    /** true: Der Server steht im Heimnetz und die Erlaubnis dafür fehlt, die App soll danach fragen. */
    val askLocalNetwork: StateFlow<Boolean> = _askLocalNetwork.asStateFlow()
    private var localNetworkDeclined = false

    /** @return true, wenn die App jetzt nach der Erlaubnis fragt und der Fehler nicht zusätzlich gemeldet werden muss */
    private fun askForLocalNetwork(e: ApiException): Boolean {
        if (!e.localNetworkBlocked || localNetworkDeclined) return false
        _askLocalNetwork.value = true
        return true
    }

    /** Vor dem Anmelden bewusst angestossen, darum auch nach einem früheren «Nicht jetzt» wieder fragen. */
    fun requestLocalNetwork() {
        localNetworkDeclined = false
        _askLocalNetwork.value = true
    }

    /** Erst beim nächsten Öffnen der App wieder fragen. */
    fun declineLocalNetwork() {
        localNetworkDeclined = true
        _askLocalNetwork.value = false
    }

    fun onLocalNetworkAllowed() {
        _askLocalNetwork.value = false
        if (_auth.value is AuthState.LoggedIn) {
            // sofort neu verbinden statt den nächsten Versuch abzuwarten
            live.stop()
            if (foreground) live.start()
            refreshAll()
            touchWidgets()
            checkForUpdate()
        }
    }

    // ---------- lifecycle ----------
    private var foreground = false
    fun onForeground() {
        foreground = true
        localNetworkDeclined = false
        // Die Erlaubnis kann inzwischen in den Einstellungen erteilt worden sein
        if (_askLocalNetwork.value && !LocalNetworkPermission.isMissing(getApplication())) _askLocalNetwork.value = false
        if (_auth.value is AuthState.LoggedIn) {
            live.start()
            refreshAll()
        }
    }

    fun onBackground() {
        foreground = false
        live.stop()
        // Ein noch laufendes Laden könnte jetzt am gesperrten Netz scheitern, der Auftrag übernimmt
        widgetJob?.cancel()
        WidgetRefreshWorker.enqueue(getApplication())
    }

    private fun onLoggedIn() {
        if (foreground) live.start()
        refreshAll()
        touchWidgets()
        viewModelScope.launch { PushSetup.sync(getApplication(), appStart = true) }
        checkForUpdate()
        pendingListId?.let { pendingListId = null; openFromWidget(it) }
        viewModelScope.launch {
            // keep display name / admin flag fresh
            runCatching { api.me() }.onSuccess {
                _auth.value = AuthState.LoggedIn(it)
                store.saveUser(it)
            }.onFailure { if (it is ApiException && it.status == 401) sessionExpired() }
        }
    }

    private suspend fun sessionExpired() {
        live.stop()
        api.token = null
        store.clearToken()
        _auth.value = AuthState.LoggedOut(api.baseUrl)
        _stack.value = listOf(Screen.Lists)
        _messages.tryEmit("Bitte erneut anmelden")
    }

    // ---------- helpers ----------
    private fun launchSafe(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: ApiException) {
            if (e.status == 401 && api.token != null) sessionExpired()
            else if (!askForLocalNetwork(e)) _messages.tryEmit(e.message ?: "Fehler")
        }
    }

    /** Wie launchSafe, lädt danach aber auch die Widgets neu. */
    private fun launchChange(block: suspend () -> Unit) = launchSafe {
        block()
        touchWidgets()
    }

    fun refreshAll() {
        launchSafe {
            _refreshing.value = true
            try {
                refreshListsNow()
                refreshInvitationsNow()
                currentId()?.let { _current.value = api.list(it) }
            } finally {
                _refreshing.value = false
            }
        }
    }

    private suspend fun refreshListsNow() { _lists.value = api.lists() }
    private suspend fun refreshInvitationsNow() { _invitations.value = api.invitations() }
    private fun refreshLists() = launchSafe { refreshListsNow() }
    private fun refreshInvitations() = launchSafe { refreshInvitationsNow() }
    private fun refreshCurrent(id: Long) = launchSafe {
        try {
            _current.value = api.list(id)
        } catch (e: ApiException) {
            if (e.status == 404) {
                _messages.tryEmit("Diese Liste ist nicht mehr verfügbar")
                back()
            } else throw e
        }
    }

    // ---------- navigation ----------
    fun open(screen: Screen) {
        if (screen is Screen.ListDetail) {
            _current.value = _lists.value.firstOrNull { it.id == screen.listId }
            refreshCurrent(screen.listId)
        }
        if (screen is Screen.Invitations) refreshInvitations()
        _stack.update { if (screen == Screen.Lists) listOf(Screen.Lists) else it + screen }
    }

    /** @return false when there is nothing to go back to */
    fun back(): Boolean {
        if (_stack.value.size <= 1) return false
        _stack.update { it.dropLast(1) }
        return true
    }

    // ---------- auth ----------
    fun authenticate(serverInput: String, username: String, password: String, register: Boolean, displayName: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            val url = normalizeServerUrl(serverInput)
            if (url.isBlank()) { onError("Bitte Server-Adresse eingeben"); return@launch }
            api.baseUrl = url
            api.token = null
            try {
                val res = if (register) api.register(username.trim(), password, displayName.trim())
                else api.login(username.trim(), password)
                api.token = res.token
                store.save(url, res.token, res.user)
                _stack.value = listOf(Screen.Lists)
                _auth.value = AuthState.LoggedIn(res.user)
                onLoggedIn()
            } catch (e: ApiException) {
                if (e.localNetworkBlocked) requestLocalNetwork()
                onError(e.message ?: "Fehler")
            }
        }
    }

    suspend fun checkServer(serverInput: String): Result<Pair<String, Boolean>> {
        val url = normalizeServerUrl(serverInput)
        val previous = api.baseUrl
        api.baseUrl = url
        return try {
            val cfg = api.config()
            Result.success(cfg.instanceName to cfg.registrationOpen)
        } catch (e: ApiException) {
            api.baseUrl = previous
            Result.failure(e)
        }
    }

    fun logout() {
        viewModelScope.launch {
            val url = api.baseUrl
            val token = api.token
            try {
                api.logout()
            } catch (e: ApiException) {
                // Ohne Verbindung bliebe die Sitzung auf dem Server gültig. 401: dort ist sie schon beendet.
                if (token != null && e.status != 401) {
                    LogoutWorker.enqueue(getApplication(), url, token)
                    _messages.tryEmit("Server nicht erreichbar, die Abmeldung dort wird nachgeholt")
                }
            }
            live.stop()
            api.token = null
            store.clearToken()
            _lists.value = emptyList()
            _current.value = null
            _invitations.value = emptyList()
            _stack.value = listOf(Screen.Lists)
            _auth.value = AuthState.LoggedOut(api.baseUrl)
            touchWidgets()
        }
    }

    fun updateDisplayName(name: String) = launchSafe {
        val u = api.updateDisplayName(name)
        _auth.value = AuthState.LoggedIn(u)
        store.saveUser(u)
        _messages.tryEmit("Gespeichert")
    }

    fun changePassword(current: String, new: String, onDone: () -> Unit) = launchSafe {
        api.changePassword(current, new)
        _messages.tryEmit("Passwort geändert, andere Geräte wurden abgemeldet")
        onDone()
    }

    // ---------- lists ----------
    fun createList(name: String) = launchSafe {
        val l = api.createList(name)
        refreshListsNow()
        open(Screen.ListDetail(l.id))
    }

    fun renameList(id: Long, name: String) = launchChange {
        api.renameList(id, name)
        refreshListsNow()
        _current.value = api.list(id)
    }

    fun deleteList(id: Long) = launchChange {
        api.deleteList(id)
        back()
        refreshListsNow()
    }

    fun leaveList(id: Long) = launchChange {
        api.leaveList(id)
        back()
        refreshListsNow()
    }

    fun clearChecked(id: Long) = launchChange {
        api.clearChecked(id)
        _current.value = api.list(id)
    }

    // ---------- items ----------
    fun addItem(listId: Long, name: String, spec: String) = launchChange {
        api.addItem(listId, name.trim(), spec.trim())
        _current.value = api.list(listId)
    }

    fun toggle(item: Item) {
        // optimistic update for a snappy UI
        _current.update { list ->
            list?.copy(items = list.items.map {
                if (it.id == item.id) it.copy(checked = !item.checked, checkedAt = Instant.now().toString()) else it
            })
        }
        launchSafe {
            try {
                api.setChecked(item.id, !item.checked)
                touchWidgets()
            } finally {
                _current.value = api.list(item.listId)
            }
        }
    }

    fun editItem(item: Item, name: String, spec: String) = launchChange {
        api.editItem(item.id, name.trim(), spec.trim())
        _current.value = api.list(item.listId)
    }

    fun deleteItem(item: Item) = launchChange {
        api.deleteItem(item.id)
        _current.value = api.list(item.listId)
    }

    // ---------- sharing ----------
    fun loadPending(listId: Long) = launchSafe { _pending.value = api.pendingInvitations(listId) }

    fun invite(listId: Long, username: String, onResult: (String?) -> Unit) = viewModelScope.launch {
        try {
            val inv = api.invite(listId, username.trim())
            _pending.value = api.pendingInvitations(listId)
            _messages.tryEmit("${inv.invitee.displayName} wurde eingeladen")
            onResult(null)
        } catch (e: ApiException) {
            onResult(e.message)
        }
    }

    fun cancelInvitation(listId: Long, invId: Long) = launchSafe {
        api.cancelInvitation(listId, invId)
        _pending.value = api.pendingInvitations(listId)
    }

    fun removeMember(listId: Long, userId: Long) = launchSafe {
        api.removeMember(listId, userId)
        _current.value = api.list(listId)
    }

    fun accept(inv: Invitation) = launchSafe {
        val l = api.accept(inv.id)
        refreshInvitationsNow()
        refreshListsNow()
        _stack.value = listOf(Screen.Lists)
        open(Screen.ListDetail(l.id))
    }

    fun decline(inv: Invitation) = launchSafe {
        api.decline(inv.id)
        refreshInvitationsNow()
    }

    override fun onCleared() {
        live.stop()
    }
}
