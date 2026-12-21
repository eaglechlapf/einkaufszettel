package de.einkaufszettel.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import de.einkaufszettel.app.data.User

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(vm: AppViewModel, me: User) {
    var displayName by remember(me.displayName) { mutableStateOf(me.displayName) }
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Konto") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
            )
        },
        snackbarHost = {},
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(me.username, me.displayName, 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(me.displayName, style = MaterialTheme.typography.titleLarge)
                            Text("@${me.username}" + if (me.isAdmin) " · Administrator" else "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text("Server: ${vm.serverUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(displayName, { displayName = it }, label = { Text("Anzeigename") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(enabled = displayName.isNotBlank() && displayName != me.displayName, onClick = { vm.updateDisplayName(displayName.trim()) }) {
                        Text("Speichern")
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Design", style = MaterialTheme.typography.titleMedium)
                    val modes = listOf(
                        Triple("system", "System", Icons.Filled.BrightnessAuto),
                        Triple("light", "Hell", Icons.Filled.LightMode),
                        Triple("dark", "Dunkel", Icons.Filled.DarkMode),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { i, (key, label, icon) ->
                            SegmentedButton(
                                selected = themeMode == key,
                                onClick = { vm.setThemeMode(key) },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                                icon = { Icon(icon, null, Modifier.size(18.dp)) },
                            ) { Text(label) }
                        }
                    }
                    Text("„System“ folgt der Einstellung deines Handys.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Passwort ändern", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(current, { current = it }, label = { Text("Aktuelles Passwort") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(new, { new = it }, label = { Text("Neues Passwort (mind. 8 Zeichen)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Button(enabled = current.isNotEmpty() && new.length >= 8, onClick = {
                        vm.changePassword(current, new) { current = ""; new = "" }
                    }) { Text("Passwort ändern") }
                }
            }
            AppVersionCard(vm)
            if (me.isAdmin) {
                OutlinedButton(onClick = { uri.openUri(vm.serverUrl.trimEnd('/') + "/#/admin") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Administration im Browser öffnen")
                }
            }
            OutlinedButton(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Filled.Logout, null)
                Spacer(Modifier.width(8.dp))
                Text("Abmelden")
            }
        }
    }
}
