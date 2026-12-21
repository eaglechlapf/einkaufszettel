package de.einkaufszettel.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.einkaufszettel.app.data.ShoppingList
import de.einkaufszettel.app.data.User

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListsScreen(vm: AppViewModel, me: User) {
    val lists by vm.lists.collectAsStateWithLifecycle()
    val invitations by vm.invitations.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Meine Listen") },
                actions = {
                    IconButton(onClick = { vm.open(Screen.Invitations) }) {
                        BadgedBox(badge = { if (invitations.isNotEmpty()) Badge { Text("${invitations.size}") } }) {
                            Icon(Icons.Filled.Mail, "Einladungen")
                        }
                    }
                    IconButton(onClick = { vm.open(Screen.Account) }) {
                        Avatar(me.username, me.displayName, 30.dp)
                    }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("Neue Liste") },
            )
        },
        snackbarHost = {},
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.refreshAll() },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
          androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            UpdateBanner(vm, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            if (lists.isEmpty() && !refreshing) {
                EmptyState(
                    emoji = "🛒",
                    text = "Noch keine Listen.\nErstelle deine erste Einkaufsliste!",
                    hint = if (invitations.isNotEmpty()) "Du hast ${invitations.size} offene Einladung(en)." else null,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(170.dp),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(lists, key = { it.id }) { list ->
                        ListCard(list) { vm.open(Screen.ListDetail(list.id)) }
                    }
                }
            }
          }
        }
    }

    if (creating) {
        TextInputDialog(
            title = "Neue Liste",
            label = "Name",
            confirm = "Erstellen",
            onDismiss = { creating = false },
            onConfirm = { vm.createList(it) },
        )
    }
}

@Composable
private fun ListCard(list: ShoppingList, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.List, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.padding(4.dp))
                Text(list.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(10.dp))
            Text("${list.openCount}", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(
                if (list.members.size > 1) "offen · geteilt mit ${list.members.size - 1}" else "Artikel offen",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (list.members.size > 1) {
                Spacer(Modifier.height(10.dp))
                AvatarRow(list.members.map { it.username to it.displayName }, 26.dp)
            }
        }
    }
}

@Composable
fun EmptyState(emoji: String, text: String, hint: String? = null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Text(emoji, style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.height(12.dp))
            Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            hint?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
