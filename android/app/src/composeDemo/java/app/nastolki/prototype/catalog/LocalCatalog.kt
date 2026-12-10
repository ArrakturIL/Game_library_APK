package app.nastolki.prototype.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
internal fun LocalCatalog(store: CatalogStore, onOpenCase: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var deleteOpen by rememberSaveable { mutableStateOf(false) }
    var readRetry by remember { mutableIntStateOf(0) }
    var writeBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val toast = remember { SnackbarHostState() }

    var games by remember { mutableStateOf<List<GameDocument>?>(null) }
    var readError by remember { mutableStateOf(false) }
    LaunchedEffect(store, readRetry) {
        readError = false
        store.observe().catch { readError = true }.collect { games = it }
    }
    val match = normalizeTitle(query)
    val shown = remember(games, match) { games?.filter { normalizeTitle(it.title).contains(match) } }
    val selected = games?.firstOrNull { it.id == selectedId }

    fun edit(game: GameDocument?) {
        editorId = game?.id
        title = game?.title.orEmpty()
        note = game?.note.orEmpty()
        message = null
        editorOpen = true
    }

    fun save() {
        if (writeBusy) return
        if (title.isBlank()) {
            message = "Введи название игры."
            return
        }
        writeBusy = true
        scope.launch {
            try {
                val saved = store.save(editorId, title, note)
                editorOpen = false
                if (editorId != null) selectedId = saved.id else query = ""
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "Не удалось сохранить. Введённый текст остался, попробуй ещё раз."
            } finally {
                writeBusy = false
            }
        }
    }

    BackHandler(selectedId != null && !editorOpen && !deleteOpen) { selectedId = null }
    Scaffold(
        snackbarHost = { SnackbarHost(toast) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            if (selected != null) {
                TextButton(onClick = { selectedId = null }) { Text("К коллекции") }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(selected.title, style = MaterialTheme.typography.headlineMedium)
                    Text(selected.note.ifBlank { "Заметок пока нет" }, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { edit(selected) }) { Text("Изменить") }
                        TextButton(onClick = { deleteOpen = true }) { Text("Удалить") }
                    }
                }
            } else {
                Text("Мои игры", style = MaterialTheme.typography.headlineLarge)
                if (games != null) Text("Игр в коллекции: ${games?.size}")
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, label = { Text("Поиск по названию") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("Сбросить") }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { edit(null) }, enabled = games != null && !readError) { Text("Добавить игру") }
                    TextButton(onClick = onOpenCase) { Text("Проба футляра") }
                }
                when {
                    readError -> Column {
                        Text("Не удалось открыть каталог.")
                        TextButton(onClick = { readRetry++ }) { Text("Попробовать снова") }
                    }
                    shown == null -> CircularProgressIndicator()
                    shown.isEmpty() -> Text(
                        if (match.isEmpty()) "Коллекция пока пуста. Добавь первую игру."
                        else "По этому названию ничего не найдено.",
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(156.dp),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(shown, key = { it.id }) { game ->
                            Card(onClick = { selectedId = game.id }) {
                                Column(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(14.dp)) {
                                    Text(game.title, style = MaterialTheme.typography.titleMedium)
                                    if (game.note.isNotBlank()) Text(
                                        game.note, style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editorOpen) AlertDialog(
        onDismissRequest = { if (!writeBusy) editorOpen = false },
        title = { Text(if (editorId == null) "Новая игра" else "Изменить игру") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title, onValueChange = { if (it.length <= 240) title = it },
                    label = { Text("Название") }, singleLine = true, enabled = !writeBusy,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = note, onValueChange = { if (it.length <= 4000) note = it },
                    label = { Text("Заметка (необязательно)") }, enabled = !writeBusy,
                    minLines = 2, maxLines = 4,
                    keyboardActions = KeyboardActions.Default,
                )
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = ::save, enabled = !writeBusy) { Text(if (writeBusy) "Сохраняю…" else "Сохранить") } },
        dismissButton = { TextButton(onClick = { editorOpen = false }, enabled = !writeBusy) { Text("Отмена") } },
    )

    if (deleteOpen && selected != null) AlertDialog(
        onDismissRequest = { if (!writeBusy) deleteOpen = false },
        title = { Text("Удалить игру?") },
        text = { Text("«${selected.title}» исчезнет из этой коллекции.") },
        confirmButton = {
            TextButton(onClick = {
                if (!writeBusy) {
                    writeBusy = true
                    scope.launch {
                        try {
                            store.delete(selected.id)
                            selectedId = null
                            deleteOpen = false
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            deleteOpen = false
                            toast.showSnackbar("Не удалось удалить игру.")
                        } finally {
                            writeBusy = false
                        }
                    }
                }
            }, enabled = !writeBusy) { Text("Удалить") }
        },
        dismissButton = { TextButton(onClick = { deleteOpen = false }, enabled = !writeBusy) { Text("Отмена") } },
    )
}
