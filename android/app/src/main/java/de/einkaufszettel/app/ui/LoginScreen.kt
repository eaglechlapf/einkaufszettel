package de.einkaufszettel.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.einkaufszettel.app.data.ApiException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(vm: AppViewModel, savedServer: String) {
    var server by rememberSaveable { mutableStateOf(savedServer) }
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var register by rememberSaveable { mutableStateOf(false) }
    var showPw by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var serverInfo by remember { mutableStateOf<String?>(null) }
    var localNetworkBlocked by remember { mutableStateOf(false) }
    val askingLocalNetwork by vm.askLocalNetwork.collectAsStateWithLifecycle()
    var registrationOpen by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    // Check the server while typing (debounced) to show its name and whether sign-up is allowed
    LaunchedEffect(server, askingLocalNetwork) {
        serverInfo = null
        localNetworkBlocked = false
        if (server.length < 4) return@LaunchedEffect
        delay(600)
        vm.checkServer(server)
            .onSuccess { (name, open) -> serverInfo = "✓ Verbunden mit „$name“"; registrationOpen = open; if (!open) register = false }
            .onFailure { serverInfo = null; localNetworkBlocked = it is ApiException && it.localNetworkBlocked }
    }

    // Statt der Fehlermeldung kommt die Frage nach der Erlaubnis, danach zählt der alte Fehler nicht mehr
    LaunchedEffect(askingLocalNetwork) { error = null }

    // http:// is fine inside the home network, but everything travels unencrypted: say so
    val insecure = server.trim().startsWith("http://", ignoreCase = true)
    val serverHint: (@Composable () -> Unit)? = if (serverInfo != null || insecure || localNetworkBlocked) {
        {
            Column {
                serverInfo?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                if (localNetworkBlocked) {
                    Text("Dieser Server steht im Heimnetz. Android verlangt dafür deine Erlaubnis.")
                    TextButton(onClick = { vm.requestLocalNetwork() }) { Text("Erlauben") }
                }
                if (insecure) {
                    Text(
                        "Unverschlüsselte Verbindung (http): Passwort und Listen sind im Netz mitlesbar. Nur im eigenen Heimnetz verwenden.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    } else null

    fun submit() {
        error = null
        if (register && password.length < 8) { error = "Passwort muss mindestens 8 Zeichen haben"; return }
        busy = true
        vm.authenticate(server, username, password, register, displayName) { busy = false; error = it }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(72.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.ShoppingCart, null, tint = Color.White, modifier = Modifier.size(40.dp))
            }
            Text("Einkaufszettel", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                if (register) "Neues Konto erstellen" else "Melde dich bei deinem Server an",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = server,
                onValueChange = { server = it },
                label = { Text("Server-Adresse") },
                placeholder = { Text("z. B. https://einkauf.example.de") },
                supportingText = serverHint,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Benutzername") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            if (register) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Anzeigename (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(if (register) "Passwort (mind. 8 Zeichen)" else "Passwort") },
                singleLine = true,
                visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPw = !showPw }) {
                        Icon(if (showPw) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Passwort anzeigen")
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!busy) submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { scope.launch { submit() } },
                enabled = !busy && server.isNotBlank() && username.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Text(if (register) "Registrieren" else "Anmelden")
            }
            if (registrationOpen) {
                TextButton(onClick = { register = !register; error = null }) {
                    Text(if (register) "Schon ein Konto? Anmelden" else "Noch kein Konto? Registrieren")
                }
            }
        }
    }
}
