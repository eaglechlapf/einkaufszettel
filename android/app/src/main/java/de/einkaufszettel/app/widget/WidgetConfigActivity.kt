package de.einkaufszettel.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.einkaufszettel.app.MainActivity
import de.einkaufszettel.app.data.ApiException
import de.einkaufszettel.app.data.SessionStore
import de.einkaufszettel.app.data.ShoppingList
import de.einkaufszettel.app.ui.theme.EinkaufszettelTheme
import kotlinx.coroutines.launch

/** Wird beim Platzieren des Widgets geöffnet: welche Liste soll es zeigen? */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Abbrechen (Zurück) entfernt das Widget wieder
        setResult(RESULT_CANCELED, resultIntent())
        if (!isValidWidgetId(appWidgetId)) {
            finish()
            return
        }
        enableEdgeToEdge()
        val store = SessionStore(applicationContext)
        setContent {
            val mode by store.themeMode.collectAsState(initial = "system")
            val dark = when (mode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            EinkaufszettelTheme(dark = dark) {
                ConfigScreen(onPick = ::pick, onOpenApp = ::openApp)
            }
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)

    private suspend fun pick(list: ShoppingList) {
        WidgetPrefs.setListId(this, appWidgetId, list.id)
        ListWidget.refresh(this, appWidgetId)
        WidgetRefreshWorker.enqueue(applicationContext) // meldet das Handy für Push-Signale an
        setResult(RESULT_OK, resultIntent())
        finish()
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}

private sealed interface ConfigState {
    data object Loading : ConfigState
    data object LoggedOut : ConfigState
    data object NoLocalNetwork : ConfigState
    data class Failed(val message: String) : ConfigState
    data class Lists(val lists: List<ShoppingList>) : ConfigState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfigScreen(onPick: suspend (ShoppingList) -> Unit, onOpenApp: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<ConfigState>(ConfigState.Loading) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        state = ConfigState.Loading
        val api = widgetApi(context)
        state = if (api == null) {
            ConfigState.LoggedOut
        } else {
            try {
                ConfigState.Lists(api.lists())
            } catch (e: ApiException) {
                when {
                    e.status == 401 -> ConfigState.LoggedOut
                    e.localNetworkBlocked -> ConfigState.NoLocalNetwork
                    else -> ConfigState.Failed(e.message ?: "Fehler")
                }
            }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Liste für das Widget") }) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            when (val s = state) {
                ConfigState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                ConfigState.LoggedOut -> Hint("Bitte zuerst in der App anmelden.", "App öffnen", onOpenApp)
                ConfigState.NoLocalNetwork -> Hint(
                    "Dein Server steht im Heimnetz. Erlaube der App zuerst den Zugriff darauf und füge das Widget danach hinzu.",
                    "App öffnen", onOpenApp,
                )
                is ConfigState.Failed -> Hint(s.message, "Erneut versuchen") { attempt++ }
                is ConfigState.Lists -> if (s.lists.isEmpty()) {
                    Hint("Du hast noch keine Liste. Lege zuerst in der App eine an.", "App öffnen", onOpenApp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(s.lists, key = { it.id }) { list ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { scope.launch { onPick(list) } },
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(list.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${list.openCount} offen",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String, button: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onClick, modifier = Modifier.padding(top = 16.dp)) { Text(button) }
    }
}
