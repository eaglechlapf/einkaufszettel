package de.einkaufszettel.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Hinweis oben in der Listenübersicht, wenn eine neue App-Version bereitsteht. */
@Composable
fun UpdateBanner(vm: AppViewModel, modifier: Modifier = Modifier) {
    val u by vm.update.collectAsStateWithLifecycle()
    if (!u.showBanner) return
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SystemUpdate, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Version ${u.newVersion} ist verfügbar",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                "Du hast ${vm.appVersion}. Deine Listen bleiben beim Update erhalten.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            UpdateActions(vm, u, showLater = true)
        }
    }
}

@Composable
private fun UpdateActions(vm: AppViewModel, u: UpdateUi, showLater: Boolean) {
    if (u.downloading) {
        LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth())
        Text("Wird geladen …", style = MaterialTheme.typography.bodySmall)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.installUpdate() }) { Text("Installieren") }
            if (showLater) TextButton(onClick = { vm.dismissUpdate() }) { Text("Später") }
        }
    }
}

/** Abschnitt im Konto: Version und manuelle Prüfung. */
@Composable
fun AppVersionCard(vm: AppViewModel) {
    val u by vm.update.collectAsStateWithLifecycle()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("App", style = MaterialTheme.typography.titleMedium)
            Text("Installierte Version: ${vm.appVersion}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (u.newVersion != null) {
                Text("Neue Version ${u.newVersion} verfügbar", style = MaterialTheme.typography.bodyLarge)
                UpdateActions(vm, u, showLater = false)
            } else {
                OutlinedButton(onClick = { vm.checkForUpdate(manual = true) }) { Text("Nach Updates suchen") }
            }
        }
    }
}
