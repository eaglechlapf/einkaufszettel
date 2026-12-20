package de.einkaufszettel.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.einkaufszettel.app.Catalog
import de.einkaufszettel.app.data.Item
import de.einkaufszettel.app.data.ShoppingList
import de.einkaufszettel.app.data.User
import de.einkaufszettel.app.ui.theme.TileRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(vm: AppViewModel, listId: Long, me: User) {
    val list by vm.current.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }

    val l = list?.takeIf { it.id == listId }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                },
                title = {
                    Column {
                        Text(l?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (l != null && l.members.size > 1) {
                            Text(
                                l.members.joinToString(", ") { it.displayName },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { sharing = true; vm.loadPending(listId) }) { Icon(Icons.Filled.PersonAdd, "Teilen") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mehr") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Umbenennen") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; renaming = true })
                        DropdownMenuItem(text = { Text("„Zuletzt gekauft“ leeren") }, leadingIcon = { Icon(Icons.Filled.CleaningServices, null) },
                            onClick = { menu = false; vm.clearChecked(listId) })
                        DropdownMenuItem(text = { Text("Liste verlassen") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null) },
                            onClick = { menu = false; confirmLeave = true })
                        if (l?.isOwner == true) {
                            DropdownMenuItem(
                                text = { Text("Liste löschen", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = { if (l != null) AddBar(vm, l) },
        snackbarHost = {},
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.refreshAll() },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            if (l == null) return@PullToRefreshBox
            val open = l.items.filter { !it.checked }
            val done = l.items.filter { it.checked }.take(60)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (open.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🎉", fontSize = 48.sp)
                            Text("Alles erledigt!", style = MaterialTheme.typography.titleMedium)
                            Text("Füge unten neue Artikel hinzu.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(open, key = { it.id }) { item ->
                    ItemTile(item, Modifier.animateItem(), onClick = { vm.toggle(item) }, onLongClick = { editing = item })
                }
                if (done.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "ZULETZT GEKAUFT",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
                        )
                    }
                    items(done, key = { it.id }) { item ->
                        ItemTile(item, Modifier.animateItem(), onClick = { vm.toggle(item) }, onLongClick = { editing = item })
                    }
                }
            }
        }
    }

    if (renaming && l != null) {
        TextInputDialog("Liste umbenennen", "Name", l.name, onDismiss = { renaming = false }, onConfirm = { vm.renameList(listId, it) })
    }
    if (confirmLeave && l != null) {
        ConfirmDialog(
            if (l.members.size == 1) "Du bist das einzige Mitglied. Beim Verlassen wird die Liste gelöscht." else "Liste „${l.name}“ wirklich verlassen?",
            "Verlassen", onDismiss = { confirmLeave = false }, onConfirm = { vm.leaveList(listId) },
        )
    }
    if (confirmDelete && l != null) {
        ConfirmDialog("„${l.name}“ für alle Mitglieder löschen?", "Löschen", onDismiss = { confirmDelete = false }, onConfirm = { vm.deleteList(listId) })
    }
    editing?.let { item -> EditItemDialog(item, onDismiss = { editing = null }, vm = vm) }
    if (sharing && l != null) ShareSheet(vm, l, me, onDismiss = { sharing = false })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemTile(item: Item, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(
        if (item.checked) MaterialTheme.colorScheme.surfaceContainerHighest else TileRed, label = "tile",
    )
    val fg = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else Color.White
    Column(
        modifier
            .aspectRatio(1f)
            .background(bg, RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
                onLongClickLabel = "Bearbeiten",
            )
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ItemPicture(item.name, done = item.checked, modifier = Modifier.fillMaxWidth(0.56f))
        Spacer(Modifier.height(4.dp))
        Text(item.name, color = fg, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        if (item.spec.isNotBlank()) {
            Text(item.spec, color = fg.copy(alpha = 0.85f), textAlign = TextAlign.Center, maxLines = 1,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Artikelbild auf einem hellen Kreis; unbekannte Artikel bekommen ein Einkaufswagen-Emoji. */
@Composable
private fun ItemPicture(name: String, done: Boolean, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val bg = when {
        !done -> Color(0xFFEFE7DF)
        dark -> Color(0xFF3A423C)
        else -> Color(0xFFF7F4F0)
    }
    Box(modifier.aspectRatio(1f).background(bg, CircleShape), contentAlignment = Alignment.Center) {
        ItemIcon(name, Modifier.fillMaxSize(0.8f))
    }
}

@Composable
private fun ItemIcon(name: String, modifier: Modifier = Modifier) {
    val res = remember(name) { Catalog.iconRes(name) }
    if (res != null) {
        Image(painterResource(res), contentDescription = null, modifier = modifier)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { Text("🛒", fontSize = 20.sp) }
    }
}

@Composable
private fun AddBar(vm: AppViewModel, list: ShoppingList) {
    var name by rememberSaveable { mutableStateOf("") }
    var spec by rememberSaveable { mutableStateOf("") }
    val openNames = remember(list.items) { list.items.filter { !it.checked }.map { it.name.lowercase() }.toSet() }
    val recent = remember(list.items) { list.items.filter { it.checked }.map { it.name } }
    val suggestions = remember(name, list.items) { Catalog.suggestions(name, recent, openNames) }

    fun submit(n: String = name) {
        if (n.isBlank()) return
        vm.addItem(list.id, n, spec)
        name = ""; spec = ""
    }

    Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            AnimatedVisibility(suggestions.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    items(suggestions) { s ->
                        SuggestionChip(
                            onClick = { submit(s) },
                            icon = { ItemIcon(s, Modifier.size(20.dp)) },
                            label = { Text(s) },
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                )
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Was wird gebraucht?") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = colors,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier.weight(1.6f),
                )
                Spacer(Modifier.width(8.dp))
                TextField(
                    value = spec,
                    onValueChange = { spec = it },
                    placeholder = { Text("Menge") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = colors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = { submit() }, enabled = name.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Hinzufügen")
                }
            }
        }
    }
}

@Composable
private fun EditItemDialog(item: Item, onDismiss: () -> Unit, vm: AppViewModel) {
    var name by remember { mutableStateOf(item.name) }
    var spec by remember { mutableStateOf(item.spec) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { ItemPicture(name, done = false, modifier = Modifier.size(56.dp)) },
        title = { Text("Artikel bearbeiten") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Artikel") }, singleLine = true)
                OutlinedTextField(spec, { spec = it }, label = { Text("Menge / Info") }, singleLine = true)
                TextButton(onClick = { vm.deleteItem(item); onDismiss() }) {
                    Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Artikel löschen", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { vm.editItem(item, name, spec); onDismiss() }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSheet(vm: AppViewModel, list: ShoppingList, me: User, onDismiss: () -> Unit) {
    val pending by vm.pending.collectAsStateWithLifecycle()
    var username by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(list.id) { vm.loadPending(list.id) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text("„${list.name}“ teilen", style = MaterialTheme.typography.titleLarge)
            Text(
                "Lade andere über ihren Benutzernamen ein. Dein Benutzername ist @${me.username}.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; error = null },
                    label = { Text("Benutzername") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        vm.invite(list.id, username) { err -> error = err; if (err == null) username = "" }
                    }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    enabled = username.isNotBlank(),
                    onClick = { vm.invite(list.id, username) { err -> error = err; if (err == null) username = "" } },
                ) { Icon(Icons.Filled.PersonAdd, "Einladen") }
            }
            Spacer(Modifier.height(8.dp))
            Text("MITGLIEDER", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            list.members.forEach { m ->
                ListItem(
                    leadingContent = { Avatar(m.username, m.displayName, 40.dp) },
                    headlineContent = { Text(m.displayName + if (m.id == me.id) " (du)" else "") },
                    supportingContent = { Text("@${m.username}" + if (m.isOwner) " · Besitzer" else "") },
                    trailingContent = if (list.isOwner && !m.isOwner) {
                        { TextButton(onClick = { vm.removeMember(list.id, m.id) }) { Text("Entfernen") } }
                    } else null,
                )
            }
            if (pending.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("AUSSTEHEND", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                pending.forEach { p ->
                    ListItem(
                        leadingContent = { Avatar(p.invitee.username, p.invitee.displayName, 40.dp) },
                        headlineContent = { Text(p.invitee.displayName) },
                        supportingContent = { Text("@${p.invitee.username} · eingeladen") },
                        trailingContent = { TextButton(onClick = { vm.cancelInvitation(list.id, p.id) }) { Text("Zurückziehen") } },
                    )
                }
            }
        }
    }
}
