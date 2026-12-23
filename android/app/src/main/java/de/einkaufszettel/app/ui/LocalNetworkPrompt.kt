package de.einkaufszettel.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.einkaufszettel.app.data.LocalNetworkPermission

/** Erklärt, wofür die App den Zugriff auf das Heimnetz braucht, und holt die Erlaubnis dann bei Android ein. */
@Composable
fun LocalNetworkPrompt(vm: AppViewModel) {
    val visible by vm.askLocalNetwork.collectAsStateWithLifecycle()
    val activity = LocalActivity.current ?: return
    // Nach zwei Ablehnungen zeigt Android keine Frage mehr, dann führt nur noch der Weg über die Einstellungen
    var viaSettings by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        when {
            granted -> vm.onLocalNetworkAllowed()
            activity.shouldShowRequestPermissionRationale(LocalNetworkPermission.NAME) -> vm.declineLocalNetwork()
            else -> viaSettings = true
        }
    }
    if (!visible) return

    AlertDialog(
        onDismissRequest = { vm.declineLocalNetwork() },
        title = { Text("Zugriff auf das Heimnetz") },
        text = {
            Text(
                "Dein Server steht im Heimnetz. Damit App und Widget ihn erreichen, verlangt Android die Erlaubnis " +
                    if (viaSettings) "«Geräte in der Nähe». Du findest sie in den Einstellungen der App unter «Berechtigungen»."
                    else "«Geräte in der Nähe». Die App verbindet sich nur mit deinem Server.",
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (viaSettings) activity.openAppSettings() else launcher.launch(LocalNetworkPermission.NAME)
            }) { Text(if (viaSettings) "Einstellungen öffnen" else "Weiter") }
        },
        dismissButton = { TextButton(onClick = { vm.declineLocalNetwork() }) { Text("Nicht jetzt") } },
    )
}

private fun Activity.openAppSettings() {
    try {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    } catch (e: ActivityNotFoundException) {
        // Gerät ohne diese Seite: Der Text im Dialog nennt den Weg, die App soll deshalb nicht abstürzen
        Log.w("LocalNetworkPrompt", "Einstellungen der App lassen sich nicht öffnen", e)
    }
}
