package de.einkaufszettel.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.einkaufszettel.app.data.User

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvitationsScreen(vm: AppViewModel, me: User) {
    val invitations by vm.invitations.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einladungen") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
            )
        },
        snackbarHost = {},
    ) { padding ->
        if (invitations.isEmpty()) {
            Column(Modifier.padding(padding)) {
                EmptyState("📭", "Keine offenen Einladungen.", "Andere können dich mit @${me.username} einladen.")
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                items(invitations, key = { it.id }) { inv ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(inv.inviter.username, inv.inviter.displayName, 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(inv.inviter.displayName) }
                                    append(" (@${inv.inviter.username}) lädt dich zur Liste ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("„${inv.list.name}“") }
                                    append(" ein.")
                                }, style = MaterialTheme.typography.bodyLarge)
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(onClick = { vm.decline(inv) }) { Text("Ablehnen") }
                                Spacer(Modifier.width(8.dp))
                                Button(onClick = { vm.accept(inv) }) { Text("Annehmen") }
                            }
                        }
                    }
                }
            }
        }
    }
}
