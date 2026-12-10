package app.nastolki.prototype.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
internal fun LocalCatalog(store: CatalogStore) {
    var query by rememberSaveable { mutableStateOf("") }
    var showIndex by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable(stateSaver = gameFieldsSaver) { mutableStateOf(GameFields()) }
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
    val shelfState = rememberLazyListState()
    val indexState = rememberLazyListState()
    var lastSearch by rememberSaveable { mutableStateOf(match) }
    LaunchedEffect(match) {
        if (lastSearch != match) {
            shelfState.requestScrollToItem(0)
            indexState.requestScrollToItem(0)
            lastSearch = match
        }
    }
    val shown = remember(games, match) { games?.filter { normalizeTitle(it.title).contains(match) } }
    val selected = games?.firstOrNull { it.id == selectedId }

    fun edit(game: GameDocument?) {
        editorId = game?.id
        draft = game?.fields() ?: GameFields()
        message = null
        editorOpen = true
    }

    fun save() {
        if (writeBusy) return
        val form = draft
        try {
            GameDocument.manual(form, 0)
        } catch (invalid: IllegalArgumentException) {
            message = invalid.message ?: "Проверь поля игры."
            return
        }
        writeBusy = true
        scope.launch {
            try {
                val saved = store.save(editorId, form)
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
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            if (selected != null) {
                TextButton(onClick = { selectedId = null }) { Text("К коллекции") }
                GameDetails(
                    selected, onEdit = { edit(selected) }, onDelete = { deleteOpen = true },
                    modifier = Modifier.weight(1f),
                )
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
                    FilterChip(selected = !showIndex, onClick = { showIndex = false }, label = { Text("Полки") })
                    FilterChip(selected = showIndex, onClick = { showIndex = true }, label = { Text("Картотека") })
                }
                val body = Modifier.fillMaxWidth().weight(1f)
                when {
                    readError -> Column(body) {
                        Text("Не удалось открыть каталог.")
                        TextButton(onClick = { readRetry++ }) { Text("Попробовать снова") }
                    }
                    shown == null -> Box(body) { CircularProgressIndicator() }
                    shown.isEmpty() && match.isNotEmpty() -> Box(body) { Text("По этому названию ничего не найдено.") }
                    showIndex && shown.isEmpty() -> Box(body) { Text("Коллекция пока пуста.") }
                    showIndex -> CatalogIndex(shown, indexState, { selectedId = it.id }, body)
                    else -> CatalogShelves(shown, shelfState, { selectedId = it.id }, body)
                }
                if (games?.isEmpty() == true && !readError) Text("Добавь первую игру, чтобы поставить её на полку.")
                Button(onClick = { edit(null) }, enabled = games != null && !readError, modifier = Modifier.fillMaxWidth()) {
                    Text("Добавить игру")
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }

    if (editorOpen) CatalogForm(
        draft, { draft = it; message = null }, editorId != null, writeBusy, message,
        onCancel = { editorOpen = false }, onSave = ::save,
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

@Composable
private fun GameDetails(game: GameDocument, onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier) {
    val fields = game.fields()
    fun description(from: String, to: String, label: String): String? {
        val range = when {
            from == to -> from
            from.isBlank() -> "до $to"
            to.isBlank() -> "от $from"
            else -> "$from–$to"
        }
        return range.takeIf(String::isNotBlank)?.let { "$label: $it" }
    }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(fields.title, style = MaterialTheme.typography.headlineMedium)
        Box(Modifier.fillMaxWidth().height(225.dp)) {
            Image(painterResource(R.drawable.catalog_table), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            if (fields.coverUrl.startsWith("data:image/")) {
                LocalCover(fields.coverUrl, Modifier.align(Alignment.Center).size(172.dp))
            } else {
                val (face, ink) = boxInk(game.id)
                Surface(color = face, shadowElevation = 10.dp, modifier = Modifier.size(152.dp).align(Alignment.Center)) {
                    Box(Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                        Text(fields.title, color = ink, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        listOfNotNull(
            fields.year.takeIf(String::isNotBlank)?.let { "Год: $it" },
            description(fields.minPlayers, fields.maxPlayers, "Игроков"),
            description(fields.minMinutes, fields.maxMinutes, "Время, мин"),
            fields.minAge.takeIf(String::isNotBlank)?.let { "Возраст: $it+" },
            fields.complexity.takeIf(String::isNotBlank)?.let { "Сложность: $it из 5" },
            fields.categories.takeIf(String::isNotBlank)?.let { "Категории: $it" },
            fields.played.takeIf { it != "unset" }?.let { "Играли: ${if (it == "yes") "да" else "нет"}" },
            fields.barcodes.takeIf(String::isNotBlank)?.let { "Штрихкоды: $it" },
        ).forEach { Text(it) }
        if (fields.note.isNotBlank()) Text(fields.note, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onEdit) { Text("Изменить") }
            TextButton(onClick = onDelete) { Text("Удалить") }
        }
        Spacer(Modifier.height(14.dp))
    }
}
